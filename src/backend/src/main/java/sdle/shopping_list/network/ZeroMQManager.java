package sdle.shopping_list.network;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

import org.zeromq.SocketType;
import org.zeromq.ZContext;
import org.zeromq.ZFrame;
import org.zeromq.ZMQ;
import org.zeromq.ZMsg;

import sdle.shopping_list.CRDT.ShoppingList;
import sdle.shopping_list.database.DatabaseManager;
import sdle.shopping_list.gossip.GossipManager;
import sdle.shopping_list.gossip.GossipMessage;
import sdle.shopping_list.gossip.MembershipEntry;
import sdle.shopping_list.gossip.MembershipState;
import sdle.shopping_list.hashring.HashRing;
import sdle.shopping_list.hashring.HashRingNode;
import sdle.shopping_list.network.command.Command;

public class ZeroMQManager {

    private final HashRingNode selfNode;
    private final DatabaseManager db;
    private final HashRing hashRing;
    private final GossipManager gossipManager;

    private ZContext context;
    private ZMQ.Socket router; // used to receive messages from other nodes
    private final Map<String, ZMQ.Socket> dealerSockets; // used to send messages to other nodes
    private final BlockingQueue<Command> commandQueue;

    private volatile boolean running;
    private Thread reactorThread;

    private final Map<String, PendingRequest> pendingRequests;
    private final Map<String, Set<String>> pendingRebalanceAcks;

    private static final long GOSSIP_INTERVAL_MS = 1000;
    private static final long REQUEST_TIMEOUT_MS = 2000;
    private long lastGossipTime;

    public ZeroMQManager(HashRingNode selfNode, DatabaseManager db, HashRing hashRing,
            GossipManager gossipManager) {
        this.selfNode = selfNode;
        this.db = db;
        this.hashRing = hashRing;
        this.gossipManager = gossipManager;
        this.dealerSockets = new ConcurrentHashMap<>();
        this.commandQueue = new LinkedBlockingQueue<>();
        this.pendingRequests = new ConcurrentHashMap<>();
        this.pendingRebalanceAcks = new ConcurrentHashMap<>();
    }

    public void start() {
        context = new ZContext();
        router = context.createSocket(SocketType.ROUTER);
        router.bind("tcp://*:" + (selfNode.getNodePort() + 1000)); // ZMQ port = HTTP port + 1000

        running = true;
        lastGossipTime = System.currentTimeMillis();

        reactorThread = new Thread(this::reactorLoop, "ZMQ-Reactor");
        reactorThread.start();

        System.out.println("[ZMQ] Started on port " + (selfNode.getNodePort() + 1000));
    }

    // java
    private void reactorLoop() {
        ZMQ.Poller poller = context.createPoller(1);
        poller.register(router, ZMQ.Poller.POLLIN);

        try {
            while (running && !Thread.currentThread().isInterrupted()) {
                try {
                    poller.poll(100);

                    // Handle incoming messages
                    if (poller.pollin(0)) {
                        if (running) {
                            try {
                                handleIncomingMessage();
                            } catch (Exception e) {
                                System.err.println("[ZMQ] Error handling incoming message: " + e.getMessage());
                                e.printStackTrace();
                                // continue loop to stay alive
                            }
                        } else {
                            // We are shutting down. Drain the socket but ignore content
                            // to prevent ZMQ buffer buildup until we close.
                            ZMsg.recvMsg(router).destroy();
                        }
                    }

                    // Process command queue
                    try {
                        processCommandQueue();
                    } catch (Exception e) {
                        System.err.println("[ZMQ] Error processing command queue: " + e.getMessage());
                        e.printStackTrace();
                    }

                    // Check for request timeouts
                    if (running) {
                        try {
                            checkTimeouts();
                        } catch (Exception e) {
                            System.err.println("[ZMQ] Error checking timeouts: " + e.getMessage());
                            e.printStackTrace();
                        }

                        // Perform gossip round if interval elapsed
                        if (System.currentTimeMillis() - lastGossipTime >= GOSSIP_INTERVAL_MS) {
                            try {
                                performGossipRound();
                            } catch (Exception e) {
                                System.err.println("[ZMQ] Error performing gossip round: " + e.getMessage());
                                e.printStackTrace();
                            }
                            lastGossipTime = System.currentTimeMillis();
                        }
                    }
                } catch (RuntimeException e) {
                    System.err.println("[ZMQ] Reactor loop runtime error: " + e.getMessage());
                    e.printStackTrace();
                    // avoid tight loop on repeated runtime failures
                    try {
                        Thread.sleep(100);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                    }
                }
            }
        } finally {
            cleanup();
        }
    }

    private void handleIncomingMessage() throws Exception {
        ZMsg msg = ZMsg.recvMsg(router);
        if (msg == null) {
            return;
        }

        // As it is a ROUTER socket, the first frame is the sender identity
        String senderId = msg.popString();
        // Next frame is the message type
        String messageType = msg.popString();

        // Dispatch based on message type
        switch (messageType) {
            case "GOSSIP" ->
                handleGossip(senderId, msg);
            case "GOSSIP_RESPONSE" ->
                handleGossipResponse(senderId, msg);
            case "PUT_REPLICA" ->
                handlePutReplica(senderId, msg);
            case "PUT_REPLICA_ACK" ->
                handlePutReplicaAck(senderId, msg);
            case "HINTED_HANDOFF" ->
                handleHintedHandoff(senderId, msg);
            case "HINTED_HANDOFF_ACK" ->
                handleHintedHandoffAck(senderId, msg);
            case "REBALANCE_PUT" ->
                handleRebalancePut(senderId, msg);
            case "REBALANCE_ACK" ->
                handleRebalanceAck(senderId, msg);
            case "FORWARD_PUT" ->
                handleForwardPut(senderId, msg);
            case "FORWARD_PUT_RESPONSE" ->
                handleForwardPutResponse(senderId, msg);
            case "FORWARD_GET" ->
                handleForwardGet(senderId, msg);
            case "FORWARD_GET_RESPONSE" ->
                handleForwardGetResponse(senderId, msg);
            default ->
                System.err.println("[ZMQ] Unknown message type: " + messageType);
        }

        msg.destroy();
    }

    private void handleGossip(String senderId, ZMsg msg) throws Exception {
        // Expect: [binaryJson, requestId]
        ZFrame binaryJson = msg.pop();
        String requestId = null;
        try {
            requestId = msg.popString();
        } catch (Exception e) {
            // ignore if missing
            // [DOUBT-Jose] is there a scenario where this is actually null
            System.out.println("[ZMQ] Gossip requestId missing from " + senderId);
        }

        GossipMessage incomingMsg = GossipMessage.fromBinaryJson(binaryJson.getData());

        // Give info to the gossip manager so that he can update membership table
        gossipManager.handleIncomingGossip(incomingMsg, senderId);

        // Send response gossip message  (excluding LOADED_FROM_DB entries)
        GossipMessage response = new GossipMessage(new ArrayList<>(gossipManager.getMembershipTable().values().stream()
                .filter(entry -> entry.getState() != MembershipState.LOADED_FROM_DB)
                .toList()));
        if (requestId != null) {
            sendMessageInternal(senderId, "GOSSIP_RESPONSE", response.toBinaryJson(), requestId);
        } else {
            sendMessageInternal(senderId, "GOSSIP_RESPONSE", (Object) response.toBinaryJson()); // cast is to avoid java varargs ambiguity
        }
    }

    private void handleGossipResponse(String senderId, ZMsg msg) throws Exception {
        // Expect: [binaryJson, requestId]
        ZFrame binaryJson = msg.pop();
        String requestId = null;
        try {
            requestId = msg.popString();
        } catch (Exception e) {
            // ignore if missing
            // again should be missing is that normal?
        }

        GossipMessage responseMsg = GossipMessage.fromBinaryJson(binaryJson.getData());

        gossipManager.handleIncomingGossip(responseMsg, senderId);

        // Correlate with pending request if present
        if (requestId != null) {
            PendingRequest req = pendingRequests.get(requestId);
            if (req != null) {
                req.addAck();
                // Remove completed request
                if (req.future.isDone()) {
                    pendingRequests.remove(requestId);
                }
            }
        }
    }

    private void handlePutReplica(String senderId, ZMsg msg) throws Exception {
        // Expect : [key, binaryJson, requestId]
        String key = msg.popString();
        ZFrame valueFrame = msg.pop();
        // Extract requestId (the sender sends the request as [key, value, requestId])
        String requestId = msg.popString();

        ShoppingList clientList = ShoppingList.fromBinaryJson(valueFrame.getData());
        String value;
        String existingJson = db.get(key);
        if (existingJson != null) {
            ShoppingList existingList = ShoppingList.fromJson(existingJson);
            existingList.merge(clientList);
            value = existingList.toJson();
        } else {
            ShoppingList existingList = new ShoppingList(clientList.getId(), selfNode.getNodeId().hashCode());
            existingList.merge(clientList);
            value = existingList.toJson();
        }

        db.put(key, value);
        System.out.println("[ZMQ] Replica PUT stored key=" + key);
        // Send ACK with requestId
        sendMessageInternal(senderId, "PUT_REPLICA_ACK", requestId);
        System.out.println("[ZMQ] Sent PUT_REPLICA_ACK for requestId=" + requestId);
    }

    private void handlePutReplicaAck(String senderId, ZMsg msg) {
        // Expect: [requestId]
        String requestId = msg.popString();
        PendingRequest req = pendingRequests.get(requestId);

        if (req != null) {
            req.addAck();
            System.out.println("[ZMQ] Updated pending request for requestId=" + requestId);
        }
    }

    private void handleHintedHandoff(String senderId, ZMsg msg) throws Exception {
        // Expect: [targetNodeId, key, binaryJson, requestId]
        String targetNodeId = msg.popString();
        String key = msg.popString();
        ZFrame valueFrame = msg.pop();
        String requestId = msg.popString();

        ShoppingList list = ShoppingList.fromBinaryJson(valueFrame.getData());
        db.putHintedHandoff(targetNodeId, key, list.toJson());
        System.out.println("[ZMQ] Stored hinted handoff for " + targetNodeId + ", key=" + key);

        sendMessageInternal(senderId, "HINTED_HANDOFF_ACK", requestId);
        System.out.println("[ZMQ] Sent HINTED_HANDOFF_ACK for requestId=" + requestId);
    }

    private void handleHintedHandoffAck(String senderId, ZMsg msg) {
        // Expect: [requestId]
        String requestId = msg.popString();
        PendingRequest req = pendingRequests.get(requestId);
        if (req != null) {
            req.addAck();
            System.out.println("[ZMQ] Received HINTED_HANDOFF_ACK from " + senderId + " for requestId=" + requestId);
        }
    }

    private void handleRebalancePut(String senderId, ZMsg msg) throws Exception {
        String key = msg.popString();
        ZFrame valueFrame = msg.pop();
        ShoppingList list = ShoppingList.fromBinaryJson(valueFrame.getData());

        db.put(key, list.toJson());
        System.out.println("[ZMQ] Rebalance PUT stored key=" + key);

        sendMessageInternal(senderId, "REBALANCE_ACK", key);
    }

    private void handleRebalanceAck(String senderId, ZMsg msg) {
        String key = msg.popString();
        Set<String> pending = pendingRebalanceAcks.get(key);

        if (pending != null) {
            pending.remove(senderId);

            if (pending.isEmpty()) {
                pendingRebalanceAcks.remove(key);

                List<HashRingNode> prefList = hashRing.getPreferenceList(key);
                boolean selfInPrefList = prefList.stream()
                        .anyMatch(node -> node.getNodeId().equals(selfNode.getNodeId()));

                if (!selfInPrefList) {
                    db.delete(key);
                    System.out.println("[ZMQ] Safely deleted key=" + key + " after rebalance");
                }
            }
        }
    }

    private void performGossipRound() {
        List<MembershipEntry> targets = gossipManager.selectGossipTargets();
        GossipMessage message = new GossipMessage(new ArrayList<>(gossipManager.getMembershipTable().values().stream()
                .filter(entry -> entry.getState() != MembershipState.LOADED_FROM_DB)
                .toList()));

        for (MembershipEntry target : targets) {
            String targetId = target.getNode().getNodeId();
            String requestId = UUID.randomUUID().toString();

            PendingRequest req = new PendingRequest(requestId, 1, new CompletableFuture<>(), targetId, "GOSSIP");
            pendingRequests.put(requestId, req);
            sendMessageInternal(targetId, "GOSSIP", message.toBinaryJson(), requestId);
        }
    }

    public CompletableFuture<String> sendPutReplica(String nodeId, String key, String jsonValue) {
        CompletableFuture<String> future = new CompletableFuture<>();

        submitCommand(new Command() {
            @Override
            public void execute(ZeroMQManager zmqManager) {
                String requestId = UUID.randomUUID().toString();
                PendingRequest req = new PendingRequest(requestId, 1, future, nodeId, "PUT_REPLICA");
                pendingRequests.put(requestId, req);
                System.out.println("[ZMQ] Sending PUT_REPLICA requestId=" + requestId + " for key=" + key);
                try {
                    ShoppingList shoppingList = ShoppingList.fromJson(jsonValue);
                    sendMessageInternal(nodeId, "PUT_REPLICA", key, shoppingList.toBinaryJson(), requestId);
                } catch (Exception e) {
                    System.err.println("[ZMQ] Error converting jsonValue to ShoppingList for key=" + key + ": " + e.getMessage());
                    future.completeExceptionally(e);
                }
            }
        });

        return future;
    }

    public CompletableFuture<String> sendHintedHandoff(String surrogateNodeId, String targetNodeId, String key, String jsonValue) {
        CompletableFuture<String> future = new CompletableFuture<>();

        submitCommand(new Command() {
            @Override
            public void execute(ZeroMQManager zmqManager) {
                String requestId = UUID.randomUUID().toString();
                PendingRequest req = new PendingRequest(requestId, 1, future, surrogateNodeId, "HINTED_HANDOFF");
                pendingRequests.put(requestId, req);
                System.out.println("[ZMQ] Sending HINTED_HANDOFF requestId=" + requestId + " to surrogate=" + surrogateNodeId + " for target=" + targetNodeId + ", key=" + key);
                try {
                    ShoppingList shoppingList = ShoppingList.fromJson(jsonValue);
                    sendMessageInternal(surrogateNodeId, "HINTED_HANDOFF", targetNodeId, key, shoppingList.toBinaryJson(), requestId);
                } catch (Exception e) {
                    System.err.println("[ZMQ] Error converting jsonValue to ShoppingList for hinted handoff key=" + key + ": " + e.getMessage());
                    future.completeExceptionally(e);
                }
            }
        });

        return future;
    }

    /**
     * Part of the Graceful Shutdown procedure Dump all stored Hinted Handoffs
     * to my direct successor in the ring. They are inheriting my range, so they
     * inherit my "surrogate" duties.
     */
    public void migrateStoredHandoffs() {
        // Find the successor
        HashRingNode successor = this.findSurrogateNode(selfNode);
        // Get every hinted handoff stored locally
        Map<String, Map<String, String>> allHandoffs = db.getAllHintedHandoffs();

        for (Map.Entry<String, Map<String, String>> targetEntry : allHandoffs.entrySet()) {
            String targetId = targetEntry.getKey();
            Map<String, String> items = targetEntry.getValue();

            for (Map.Entry<String, String> item : items.entrySet()) {
                String key = item.getKey();
                String jsonVal = item.getValue();

                submitCommand(new Command() {
                    @Override
                    public void execute(ZeroMQManager zmqManager) {
                        try {
                            ShoppingList sl = ShoppingList.fromJson(jsonVal);
                            System.out.println("[SHUTDOWN] Migrating handoff key=" + key + " for target " + targetId + " to successor " + successor.getNodeId());
                            sendMessageInternal(successor.getNodeId(), "HINTED_HANDOFF",
                                    targetId, key, sl.toBinaryJson(), "NO_ACK_NEEDED");
                        } catch (Exception e) {
                            System.err.println("[SHUTDOWN] Failed to migrate handoff: " + e.getMessage());
                        }
                    }
                });
            }
        }
    }

    public void sendRebalancePut(String nodeId, String key, String jsonValue) {
        submitCommand(new Command() {
            @Override
            public void execute(ZeroMQManager zmqManager) {
                pendingRebalanceAcks.computeIfAbsent(key, k -> ConcurrentHashMap.newKeySet()).add(nodeId);
                try {
                    ShoppingList shoppingList = ShoppingList.fromJson(jsonValue);
                    sendMessageInternal(nodeId, "REBALANCE_PUT", key, shoppingList.toBinaryJson());
                } catch (Exception e) {
                    System.err.println("[ZMQ] Error converting jsonValue to ShoppingList for rebalance key=" + key + ": " + e.getMessage());
                }
            }
        });
    }

    public void restoreHintedHandoff(String targetNodeId) {
        Map<String, String> handoffData = db.getHintedHandoffForNode(targetNodeId);

        for (Map.Entry<String, String> entry : handoffData.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            sendPutReplica(targetNodeId, key, value).thenAccept(result -> {
                db.deleteHintedHandoff(targetNodeId, key);
                System.out.println("[ZMQ] Restored hinted handoff for " + targetNodeId + ", key=" + key);
            });
        }
    }

    // sendMessageInternal - only called from reactor thread
    private void sendMessageInternal(String targetNodeId, String messageType, Object... parts) {
        ZMQ.Socket dealer = getOrCreateDealer(targetNodeId);

        ZMsg msg = new ZMsg();
        msg.add(messageType);

        for (Object part : parts) {
            if (part instanceof String s) {
                msg.add(s);
            } else if (part instanceof byte[] b) {
                msg.add(b);
            } else {
                throw new IllegalArgumentException("Unsupported type: " + part.getClass());
            }
        }

        if (!msg.send(dealer)) {
            gossipManager.markNodeUnresponsive(targetNodeId);
        }
    }

    private ZMQ.Socket getOrCreateDealer(String nodeId) {
        return dealerSockets.computeIfAbsent(nodeId, id -> {
            MembershipEntry entry = gossipManager.getMembershipTable().get(id);
            if (entry == null) {
                return null;
            }

            HashRingNode node = entry.getNode();
            ZMQ.Socket dealer = context.createSocket(SocketType.DEALER);
            dealer.setIdentity(selfNode.getNodeId().getBytes());
            dealer.connect("tcp://" + node.getNodeAddress() + ":" + (node.getNodePort() + 1000));

            return dealer;
        });
    }

    private void processCommandQueue() {
        Command cmd;
        while ((cmd = commandQueue.poll()) != null) {
            try {
                cmd.execute(this);
            } catch (Exception e) {
                cmd.getFuture().completeExceptionally(e);
            }
        }
    }

    private void checkTimeouts() {
        long now = System.currentTimeMillis();
        pendingRequests.entrySet().removeIf(entry -> {
            PendingRequest req = entry.getValue();
            if (now - req.startTime > REQUEST_TIMEOUT_MS) {
                req.future.completeExceptionally(new TimeoutException("Request timeout"));
                // If this was a gossip request, mark that node unresponsive
                if ("GOSSIP".equals(req.requestType) && req.nodeId != null) {
                    gossipManager.markNodeUnresponsive(req.nodeId);
                }

                return true;
            }
            return false;
        });
    }

    /**
     * Queues a command to broadcast the current membership state (which is now
     * DOWN) to random peers immediately.
     */
    public void sendShutdownGossip() {
        running = false;
        List<MembershipEntry> targets = gossipManager.selectGossipTargets();

        // Construct the message containing only self as DOWN (self is what matters)
        MembershipEntry selfEntry = gossipManager.getMembershipTable().get(selfNode.getNodeId());
        if (selfEntry == null) {
            return;
        }

        GossipMessage goodbyeMsg = new GossipMessage(List.of(selfEntry));

        for (MembershipEntry target : targets) {
            submitCommand(new Command() {
                @Override
                public void execute(ZeroMQManager zmqManager) {
                    System.out.println("[ZMQ] Sending shutdown signal to " + target.getNode().getNodeId());
                    sendMessageInternal(target.getNode().getNodeId(), "GOSSIP", (Object) goodbyeMsg.toBinaryJson());
                }
            });
        }
    }

    public void submitCommand(Command cmd) {
        commandQueue.offer(cmd);
    }

    private void cleanup() {
        dealerSockets.values().forEach(ZMQ.Socket::close);
        router.close();
        context.close();
    }

    public void shutdown() {
        running = false;
        if (reactorThread != null) {
            reactorThread.interrupt();
            try {
                reactorThread.join(5000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void handleForwardPut(String senderId, ZMsg msg) throws Exception {
        String key = msg.popString();
        ZFrame valueFrame = msg.pop();
        String requestId = msg.popString();

        System.out.println("[ZMQ] Received forwarded PUT for key=" + key);
        ShoppingList clientList = ShoppingList.fromBinaryJson(valueFrame.getData());
        String existingJson = db.get(key);
        String value;
        if (existingJson != null) {
            ShoppingList existingList = ShoppingList.fromJson(existingJson);
            existingList.merge(clientList);
            value = existingList.toJson();
        } else {
            ShoppingList existingList = new ShoppingList(clientList.getId(), selfNode.getNodeId().hashCode());
            existingList.merge(clientList);
            value = existingList.toJson();
        }

        db.put(key, value);
        System.out.println("[ZMQ] Stored forwarded PUT key=" + key);

        // Replication is already on reactor thread, use internal method
        replicateToPreferenceListInternal(key, value, senderId, requestId);
    }

    public HashRing getHashRing() {
        return hashRing;
    }

    /**
     * Replicates a PUT operation to all nodes in the preference list.
     * Handles both direct replication to UP nodes and hinted handoff for DOWN nodes.
     *
     * @param key The key being replicated
     * @param jsonValue The value to replicate
     * @param senderId Optional sender ID for sending responses (null if called from ServerNode)
     * @param requestId Optional request ID for sending responses (null if called from ServerNode)
     * @return CompletableFuture that completes when replication finishes (or times out)
     */
    public CompletableFuture<Void> replicateToPreferenceList(String key, String jsonValue, String senderId, String requestId) {
        CompletableFuture<Void> result = new CompletableFuture<>();

        submitCommand(new Command() {
            @Override
            public void execute(ZeroMQManager zmqManager) {
                replicateToPreferenceListInternal(key, jsonValue, senderId, requestId)
                        .whenComplete((v, ex) -> {
                            if (ex != null) {
                                result.completeExceptionally(ex);
                            } else {
                                result.complete(v);
                            }
                        });
            }
        });

        return result;
    }

    // Internal method - only called from reactor thread
    private CompletableFuture<Void> replicateToPreferenceListInternal(String key, String jsonValue, String senderId, String requestId) {
        List<HashRingNode> replicas = hashRing.getPreferenceList(key);
        List<HashRingNode> upNodes = gossipManager.getUpNodes();
        List<CompletableFuture<String>> futures = new ArrayList<>();

        for (HashRingNode replica : replicas) {
            if (replica.getNodeId().equals(selfNode.getNodeId())) {
                continue;
            }

            boolean isUp = upNodes.stream()
                    .anyMatch(n -> n.getNodeId().equals(replica.getNodeId()));

            if (isUp) {
                CompletableFuture<String> future = sendPutReplicaInternal(replica.getNodeId(), key, jsonValue);
                futures.add(future);
            } else {
                HashRingNode surrogate = findSurrogateNode(replica);
                if (surrogate != null) {
                    System.out.println("[ZMQ] Replica " + replica.getNodeId() + " is DOWN. Using surrogate " + surrogate.getNodeId());
                    sendHintedHandoffInternal(surrogate.getNodeId(), replica.getNodeId(), key, jsonValue);
                } else {
                    System.err.println("[ZMQ] No surrogate found for DOWN replica " + replica.getNodeId() + ". Hinted handoff skipped for key=" + key);
                }
            }
        }

        CompletableFuture<Void> result = CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new))
                .orTimeout(2, TimeUnit.SECONDS);

        if (senderId != null && requestId != null) {
            result.thenRun(() -> {
                sendMessageInternal(senderId, "FORWARD_PUT_RESPONSE", requestId, "OK");
            }).exceptionally(ex -> {
                sendMessageInternal(senderId, "FORWARD_PUT_RESPONSE", requestId, "ERROR");
                return null;
            });
        } else {
            result.exceptionally(ex -> {
                System.err.println("[ERROR] Replication failed for key=" + key);
                return null;
            });
        }

        return result;
    }

    // Internal method - only called from reactor thread
    private CompletableFuture<String> sendPutReplicaInternal(String nodeId, String key, String jsonValue) {
        CompletableFuture<String> future = new CompletableFuture<>();
        String requestId = UUID.randomUUID().toString();

        PendingRequest req = new PendingRequest(requestId, 1, future, nodeId, "PUT_REPLICA");
        pendingRequests.put(requestId, req);
        System.out.println("[ZMQ] Sending PUT_REPLICA requestId=" + requestId + " for key=" + key);
        try {
            ShoppingList shoppingList = ShoppingList.fromJson(jsonValue);
            sendMessageInternal(nodeId, "PUT_REPLICA", key, shoppingList.toBinaryJson(), requestId);
        } catch (Exception e) {
            System.err.println("[ZMQ] Error converting jsonValue to ShoppingList for key=" + key + ": " + e.getMessage());
            future.completeExceptionally(e);
        }

        return future;
    }

    // Internal method - only called from reactor thread
    private CompletableFuture<String> sendHintedHandoffInternal(String surrogateNodeId, String targetNodeId, String key, String jsonValue) {
        CompletableFuture<String> future = new CompletableFuture<>();
        String requestId = UUID.randomUUID().toString();

        PendingRequest req = new PendingRequest(requestId, 1, future, surrogateNodeId, "HINTED_HANDOFF");
        pendingRequests.put(requestId, req);

        System.out.println("[ZMQ] Sending HINTED_HANDOFF requestId=" + requestId + " to surrogate=" + surrogateNodeId + " for target=" + targetNodeId + ", key=" + key);
        try {
            ShoppingList shoppingList = ShoppingList.fromJson(jsonValue);
            sendMessageInternal(surrogateNodeId, "HINTED_HANDOFF", targetNodeId, key, shoppingList.toBinaryJson(), requestId);
        } catch (Exception e) {
            System.err.println("[ZMQ] Error converting jsonValue to ShoppingList for hinted handoff key=" + key + ": " + e.getMessage());
            future.completeExceptionally(e);
        }

        return future;
    }

    public HashRingNode findSurrogateNode(HashRingNode failedNode) {
        List<HashRingNode> upNodes = gossipManager.getUpNodes();
        if (upNodes.isEmpty()) {
            System.err.println("[WARN] No UP nodes available for surrogate selection.");
            return null;
        }

        // "White List" (Who is alive?)
        Set<String> upNodeIds = upNodes.stream()
                .map(HashRingNode::getNodeId)
                .collect(Collectors.toSet());

        // "Black List" (Nodes to skip)
        // Start with ALL nodes known to the ring...
        Set<String> nodesToSkip = hashRing.getAllNodes().stream()
                .map(HashRingNode::getNodeId)
                .collect(Collectors.toSet());

        // ...Remove the UP nodes (leaving only the SUSPECT nodes in the set)
        nodesToSkip.removeAll(upNodeIds);
        // Also skip ourselves
        nodesToSkip.add(selfNode.getNodeId());

        // Search for the next node in the ring that is UP and not in the skip list
        HashRingNode surrogate = hashRing.getNextNode(failedNode.getNodeId(), nodesToSkip);

        if (surrogate == null) {
            System.err.println("[WARN] Could not find surrogate for " + failedNode.getNodeId());
        } else {
            System.out.println("[ZMQ] Surrogate found: " + surrogate.getNodeId());
        }

        return surrogate;
    }

    private void handleForwardPutResponse(String senderId, ZMsg msg) {
        String requestId = msg.popString();
        String result = msg.popString();

        PendingRequest req = pendingRequests.get(requestId);
        if (req != null) {
            req.future.complete(result);
            pendingRequests.remove(requestId);
        }
    }

    private void handleForwardGet(String senderId, ZMsg msg) throws Exception {
        String key = msg.popString();
        String requestId = msg.popString();

        System.out.println("[ZMQ] Received forwarded GET for key=" + key);

        String value = db.get(key);

        if (value != null) {
            ShoppingList resultingList = ShoppingList.fromJson(value);
            sendMessageInternal(senderId, "FORWARD_GET_RESPONSE", requestId, resultingList.toBinaryJson());
        } else {
            sendMessageInternal(senderId, "FORWARD_GET_RESPONSE", requestId, "NOT_FOUND");
        }
    }

    private void handleForwardGetResponse(String senderId, ZMsg msg) throws Exception {
        String requestId = msg.popString();

        // HandleForwardGet returns serialized data or NOT_FOUND string
        ZFrame responseFrame = msg.pop();

        String value;

        if (responseFrame.hasData() && "NOT_FOUND".equals(new String(responseFrame.getData(), StandardCharsets.UTF_8))) {
            value = "NOT_FOUND"; // Handle the specific NOT_FOUND string flag
        } else if (responseFrame.hasData()) {
            // Convert the serialized CRDT/JSON data back to a usable JSON string
            ShoppingList resultingList = ShoppingList.fromBinaryJson(responseFrame.getData());
            value = resultingList.toJson();
        } else {
            value = null;
        }

        PendingRequest req = pendingRequests.get(requestId);
        if (req != null) {
            if ("NOT_FOUND".equals(value)) {
                req.future.completeExceptionally(new IOException("Key not found"));
            } else if (value != null) {
                req.future.complete(value); // Complete with the clean JSON string
            } else {
                req.future.completeExceptionally(new IOException("Empty response"));
            }
            pendingRequests.remove(requestId);
        }
    }

    public void sendForwardPut(String targetNodeId, String key, String value, CompletableFuture<String> future) {
        // This method is called from Command.execute(), which runs on the reactor thread
        // So we can directly send the message without submitting another command
        String requestId = UUID.randomUUID().toString();
        PendingRequest req = new PendingRequest(requestId, 1, future, targetNodeId, "FORWARD_PUT");
        pendingRequests.put(requestId, req);
        try {
            ShoppingList shoppingList = ShoppingList.fromJson(value);
            sendMessageInternal(targetNodeId, "FORWARD_PUT", key, shoppingList.toBinaryJson(), requestId);
        } catch (Exception e) {
            System.err.println("[ZMQ] Error converting jsonValue to ShoppingList for forwarded PUT key=" + key + ": " + e.getMessage());
            future.completeExceptionally(e);
        }
    }

    public void sendForwardGet(String targetNodeId, String key, CompletableFuture<String> future) {
        // This method is called from Command.execute(), which runs on the reactor thread
        // So we can directly send the message without submitting another command
        String requestId = UUID.randomUUID().toString();
        PendingRequest req = new PendingRequest(requestId, 1, future, targetNodeId, "FORWARD_GET");
        pendingRequests.put(requestId, req);
        sendMessageInternal(targetNodeId, "FORWARD_GET", key, requestId);
    }
}
