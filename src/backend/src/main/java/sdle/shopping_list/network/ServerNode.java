package sdle.shopping_list.network;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import sdle.shopping_list.CRDT.ShoppingList;
import sdle.shopping_list.database.DatabaseManager;
import sdle.shopping_list.gossip.GossipManager;
import sdle.shopping_list.hashring.HashRing;
import sdle.shopping_list.hashring.HashRingNode;

public class ServerNode {

    private final HashRingNode nodeInfo;
    private final DatabaseManager db;
    private final HashRing clusterRing;
    private final GossipManager gossipManager;
    private final ZeroMQManager zmqManager;

    public ServerNode(HashRingNode nodeInfo, String dbPath, HashRing clusterRing, List<HashRingNode> seedNodes) {
        this.nodeInfo = nodeInfo;
        this.db = new DatabaseManager(dbPath);
        this.clusterRing = clusterRing;
        this.gossipManager = new GossipManager(nodeInfo, db, clusterRing, seedNodes);
        this.zmqManager = new ZeroMQManager(nodeInfo, db, clusterRing, gossipManager);
        this.gossipManager.setZmqManager(zmqManager);
    }

    /**
     * Starts the node server
     */
    public void run() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(nodeInfo.getNodePort()), 0);
        System.out.println("[INFO] Server running at port " + nodeInfo.getNodePort());

        // HTTP endpoints for client requests\

        server.createContext("/put", this::handlePut);

        server.createContext("/get", this::handleGet);
        // Debug endpoint: returns key hash, coordinator and replication list and performs GET
        server.createContext("/debug/getinfo", this::handleDebugGet);

        new Thread(server::start).start();

        // Start ZeroMQ manager for all inter-node communication
        zmqManager.start();
    }

    /**
     * Handles client PUT requests.
     *
     * Current behaviour:
     * 1. If this node is in the preference list for the requested key:
     *    - Stores the value locally in the database.
     *    - Initiates asynchronous replication to all UP nodes in the preference list using ZeroMQ.
     *    - For DOWN replicas, uses hinted handoff (stores data on surrogate nodes).
     * 2. If this node is NOT in the preference list:
     *    - Forwards the PUT to a node in the preference list via ZeroMQ (ForwardPutCommand).
     *    - Priority order: coordinator first (if UP), then other replicas in preference list.
     *    - Waits up to 5 seconds for each forwarding attempt.
     *    - If a replica times out or fails, tries the next replica in the list.
     *    - Returns 503 (service unavailable) if all replicas fail.
     *
     * Key insight: Any node in the preference list can handle writes, not just the coordinator.
     * The coordinator is simply the preferred first choice for forwarding.
     *
     * TODOs:
     *  - Implement quorum writes: require a configurable number of replicas to acknowledge the write before responding to the client.
     *  - Add versioning and conflict resolution (CRDTs) to handle concurrent writes and ensure consistency.
     */
    // java
    private void handlePut(HttpExchange exchange) throws IOException {
        addCorsHeaders(exchange);

        if (exchange.getRequestMethod().equalsIgnoreCase("OPTIONS")) {
            exchange.sendResponseHeaders(204, -1);
            return;
        }

        if (!exchange.getRequestMethod().equalsIgnoreCase("PUT")) {
            exchange.sendResponseHeaders(405, -1);
            return;
        }

        try {
            String query = exchange.getRequestURI().getQuery();
            String key = getQueryParam(query, "key");

            if (key == null) {
                exchange.sendResponseHeaders(400, -1);
                return;
            }

            String json = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            System.out.println("Received PUT for key=" + key + " json=" + json);

            if (json.isEmpty()) {
                exchange.sendResponseHeaders(400, -1);
                return;
            }

            List<HashRingNode> preferenceList = clusterRing.getPreferenceList(key);

            boolean iAmInPreferenceList = preferenceList.stream()
                    .anyMatch(r -> r.getNodeId().equals(nodeInfo.getNodeId()));

            if (iAmInPreferenceList) {
                System.out.println("I am in preference list for key=" + key + ", storing locally.");
                ShoppingList clientList = ShoppingList.fromJson(json);
                System.out.println("[DEBUG] Merging incoming list: ");
                String existingJson = db.get(key);
                System.out.println("existingJson: " + existingJson);
                System.out.println("[DEBUG] Existing JSON for key=" + key );
                if (existingJson != null) {
                    System.out.println("[DEBUG] Merging with existing list.");

                    ShoppingList existingList = ShoppingList.fromJson(existingJson);
                    existingList.merge(clientList);
                    json = existingList.toJson();
                    System.out.println("[DEBUG] Merged list");
                } else {
                    System.out.println("[DEBUG] No existing list, storing new list.");
                    ShoppingList existingList = new ShoppingList(clientList.getId(), nodeInfo.getNodeId().hashCode());
                    existingList.merge(clientList);
                    json = existingList.toJson();
                    System.out.println("[DEBUG] Stored new list");
                }
                db.put(key, json);
                System.out.println("[INFO] PUT received: key=" + key + ", value=" + json);
                System.out.println("[INFO] Stored key locally: " + key);

                String finalJson = json;
                new Thread(() -> replicatePut(key, finalJson)).start();

                sendResponse(exchange, "Stored key=" + key);
                return;
            }

            List<HashRingNode> upNodes = gossipManager.getUpNodes();
            for (HashRingNode replica : preferenceList) {
                boolean isUp = upNodes.stream()
                        .anyMatch(n -> n.getNodeId().equals(replica.getNodeId()));

                if (isUp) {
                    System.out.println("[INFO] Forwarding PUT for key=" + key + " to node=" + replica.getNodeId());
                    try {
                        ForwardPutCommand cmd = new ForwardPutCommand(replica.getNodeId(), key, json);
                        zmqManager.submitCommand(cmd);
                        String result = cmd.getFuture().get(5, TimeUnit.SECONDS);
                        sendResponse(exchange, result);
                        return;
                    } catch (Exception e) {
                        System.err.println("[WARN] Node " + replica.getNodeId() + " failed: " + e.getMessage());
                    }
                }
            }

            exchange.sendResponseHeaders(503, -1);
        } catch (Exception e) {
            System.err.println("[ERROR] handlePut: " + e.getMessage());
            try {
                exchange.sendResponseHeaders(500, -1);
            } catch (IOException ignored) {
            }
        }
    }

    /**
     * Handles client GET requests.
     *
     * Current behaviour:
     * 1. If this node is in the preference list for the requested key:
     *    - Performs a quorum read locally (currently just returns local value).
     *    - Returns 404 if key is not found.
     * 2. If this node is NOT in the preference list:
     *    - Forwards the GET to a node in the preference list via ZeroMQ (ForwardGetCommand).
     *    - Priority order: coordinator first (if UP), then other replicas in preference list.
     *    - Waits up to 5 seconds for each forwarding attempt.
     *    - If a replica times out or fails, tries the next replica in the list.
     *    - Returns 503 (service unavailable) if all replicas fail.
     *
     * Key insight: Any node in the preference list can serve the read, not just the coordinator.
     * The coordinator is simply the preferred first choice for forwarding.
     *
     * TODOs:
     *  - Implement full quorum reads in performQuorumRead(): query multiple replicas via ZeroMQ,
     *    gather responses, and reconcile versions using CRDT merge logic.
     *  - Perform read-repair: if replicas have divergent versions, propagate the merged result
     *    back to outdated replicas to ensure eventual consistency.
     */
    private void handleGet(HttpExchange exchange) throws IOException {
        addCorsHeaders(exchange);

        if (exchange.getRequestMethod().equalsIgnoreCase("OPTIONS")) {
            exchange.sendResponseHeaders(204, -1);
            return;
        }

        if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
            exchange.sendResponseHeaders(405, -1);
            return;
        }

        String query = exchange.getRequestURI().getQuery();
        String key = getQueryParam(query, "key");

        if (key == null) {
            exchange.sendResponseHeaders(400, -1);
            return;
        }
        List<HashRingNode> preferenceList = clusterRing.getPreferenceList(key);
        
        // Check if I am in the preference list
        boolean iAmInPreferenceList = preferenceList.stream()
                .anyMatch(r -> r.getNodeId().equals(nodeInfo.getNodeId()));
        
        if (iAmInPreferenceList) {
            // I can handle this read directly - gather versions and merge
            String response = performQuorumRead(key, preferenceList);
            if (response != null) {
                sendResponse(exchange, response);
            } else {
                exchange.sendResponseHeaders(404, -1);
            }
            return;
        }
        
        List<HashRingNode> upNodes = gossipManager.getUpNodes();
        
        // I'm not in preference list - forward to nodes that are
        // Try coordinator first (preferenceList[0]) (if UP), then fall back to other replicas
        for (HashRingNode replica : preferenceList) {            
            boolean isUp = upNodes.stream()
                    .anyMatch(n -> n.getNodeId().equals(replica.getNodeId()));
            
            if (isUp) {
                try {
                    ForwardGetCommand cmd = new ForwardGetCommand(replica.getNodeId(), key);
                    zmqManager.submitCommand(cmd);
                    String response = cmd.getFuture().get(5, TimeUnit.SECONDS);
                    sendResponse(exchange, response);
                    return;
                } catch (Exception e) {
                    System.err.println("[WARN] Node " + replica.getNodeId() + " failed: " + e.getMessage());
                    // Continue to next node in preference list
                }
            }
        }
        
        // All nodes in preference list failed
        exchange.sendResponseHeaders(503, -1);
    }

    /**
     * Performs a quorum read by gathering versions from replicas and merging them.
     * 
     * Current implementation (Phase 1 - Simple):
     * - Reads local value
     * - TODO: Query other replicas in preference list via ZeroMQ
     * - TODO: Merge versions using CRDT logic
     * - TODO: Perform read repair if inconsistencies detected
     */
    private String performQuorumRead(String key, List<HashRingNode> preferenceList) {
        System.out.println("[INFO] Performing quorum read for key=" + key);
        
        // Phase 1: Just return local value
        // Later: gather from multiple replicas and merge
        String localValue = db.get(key);
        
        // TODO: Implement actual quorum read
        // List<CompletableFuture<String>> futures = new ArrayList<>();
        // for (HashRingNode replica : preferenceList) {
        //     if (!replica.getNodeId().equals(nodeInfo.getNodeId())) {
        //         futures.add(zmqManager.sendDirectRead(replica.getNodeId(), key));
        //     }
        // }
        // Gather responses, merge with CRDT logic, perform read repair
        
        return localValue;
    }

    /**
     * Replicates PUT to all UP nodes in preference list using ZeroMQ.
     *
     * Current behaviour:
     * - For each replica in the preference list:
     *     - If the replica is UP, sends a PUT_REPLICA request via ZeroMQ and tracks the ACK (with a 2 second timeout).
     *     - If the replica is DOWN, finds a surrogate node (the next UP node in the ring) and sends a HintedHandoffCommand to it.
     *         - Hinted handoff is fire-and-forget; no ACK is tracked for these.
     * - If any of the PUT_REPLICA requests fail (timeout or error), logs an error after 2 seconds.
     * - Hinted handoff ACKs are not used for quorum or error tracking.
     *
     * TODOs:
     * - Consider using hinted handoff ACKs for monitoring, but not for quorum.
     */
    private void replicatePut(String key, String json) {
        List<HashRingNode> replicas = clusterRing.getPreferenceList(key);
        List<HashRingNode> upNodes = gossipManager.getUpNodes();

        int writeQuorum = (clusterRing.getReplicationFactor() / 2) + 1;
        List<CompletableFuture<String>> futures = new ArrayList<>();

        for (HashRingNode replica : replicas) {
            if (replica.getNodeId().equals(nodeInfo.getNodeId())) {
                continue; // skip self
            }
            boolean isUp = upNodes.stream()
                    .anyMatch(n -> n.getNodeId().equals(replica.getNodeId()));
            if (!isUp) {
                HashRingNode surrogate = zmqManager.findSurrogateNode(replica);
                if (surrogate != null) {
                    System.out.println("[HANDOFF] Replica " + replica.getNodeId() + " is DOWN. Using surrogate " + surrogate.getNodeId());
                    zmqManager.submitCommand(new HintedHandoffCommand(surrogate.getNodeId(), replica.getNodeId(), key, json));
                }
                continue;
            }

            CompletableFuture<String> future = zmqManager.sendPutReplica(replica.getNodeId(), key, json);
            futures.add(future);
        }
        // If any of the replicas fail, we log an error after timeout
        // (HintedHandoffCommands are fire-and-forget, so we don't track their completion here)
        CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new))
                .orTimeout(2, TimeUnit.SECONDS)
                .exceptionally(ex -> {
                    System.err.println("[ERROR] Replication failed for key=" + key);
                    return null;
                });
    }

    /**
     * Graceful shutdown
     */
    public void shutdown() {
        System.out.println("[INFO] Shutting down node " + nodeInfo.getNodeId());
        zmqManager.shutdown();
        gossipManager.shutdown();
        db.close();
    }

    /**
     * Utility: send response
     */
    private void sendResponse(HttpExchange exchange, String response) throws IOException {
        addCorsHeaders(exchange);
        exchange.sendResponseHeaders(200, response.getBytes().length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(response.getBytes());
        }
    }

    /**
     * Utility: apply permissive CORS headers for browser clients
     */
    private void addCorsHeaders(HttpExchange exchange) {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, PUT, OPTIONS");
    }

    /**
     * Utility: extract query param
     */
    private String getQueryParam(String query, String key) {
        if (query == null) {
            return null;
        }
        for (String param : query.split("&")) {
            String[] parts = param.split("=");
            if (parts.length == 2 && parts[0].equals(key)) {
                return parts[1];
            }
        }
        return null;
    }

    public HashRingNode getNodeInfo() {
        return nodeInfo;
    }

    /**
     * Debug handler: returns key hash, coordinator, replication list and
     * performs GET
     *
     * NOTE: This handler is for debugging and development purposes only.
     * It is not production-grade code and is intended to help verify correctness
     * and cluster state during development.
     */
    private void handleDebugGet(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
            exchange.sendResponseHeaders(405, -1);
            return;
        }

        String query = exchange.getRequestURI().getQuery();
        String key = getQueryParam(query, "key");
        if (key == null) {
            exchange.sendResponseHeaders(400, -1);
            return;
        }

        // Get coordinator and replica list
        HashRingNode coordinator = clusterRing.getCoordinator(key);
        List<HashRingNode> replicas = clusterRing.getPreferenceList(key);

        // Determine if this node is part of the preference list (a replica)
        boolean iAmInPreferenceList = replicas.stream()
                .anyMatch(r -> r.getNodeId().equals(nodeInfo.getNodeId()));

        // Try to obtain the value:
        // - If this node is in the preference list: read locally (do NOT redirect to coordinator)
        // - Otherwise: perform the existing behavior and forward to coordinator (if present & up)
        String value = null;
        if (iAmInPreferenceList) {
            value = db.get(key);
            // Note: per requirement, do NOT forward to coordinator even if local value is null.
        } else {
            // Node is not in preference list -> forward to coordinator (if available)
            if (coordinator == null) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            List<HashRingNode> upNodes = gossipManager.getUpNodes();
            boolean coordinatorIsUp = upNodes.stream()
                    .anyMatch(n -> n.getNodeId().equals(coordinator.getNodeId()));
            if (!coordinatorIsUp) {
                exchange.sendResponseHeaders(503, -1);
                return;
            }
            try {
                ForwardGetCommand cmd = new ForwardGetCommand(coordinator.getNodeId(), key);
                zmqManager.submitCommand(cmd);
                value = cmd.getFuture().get(5, TimeUnit.SECONDS);
            } catch (Exception e) {
                System.err.println("[ERROR] Failed forwarding GET (debug): " + e.getMessage());
                exchange.sendResponseHeaders(502, -1);
                return;
            }
        }

        // Build a pretty JSON response; exclude coordinator from replicas to avoid duplication
        String indent = "  ";
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append(indent).append("\"key\": \"").append(escapeJson(key)).append("\",\n");

        sb.append(indent).append("\"coordinator\": ");
        if (coordinator != null) {
            sb.append("{\n");
            sb.append(indent).append(indent).append("\"id\": \"").append(escapeJson(coordinator.getNodeId())).append("\",\n");
            sb.append(indent).append(indent).append("\"host\": \"").append(escapeJson(coordinator.getNodeAddress())).append("\",\n");
            sb.append(indent).append(indent).append("\"port\": ").append(coordinator.getNodePort()).append("\n");
            sb.append(indent).append("},\n");
        } else {
            sb.append("null,\n");
        }

        sb.append(indent).append("\"replicas\": [\n");
        // Only include replicas that are NOT the coordinator
        boolean first = true;
        for (HashRingNode r : replicas) {
            if (coordinator != null && r.getNodeId().equals(coordinator.getNodeId())) {
                continue;
            }
            if (!first) {
                sb.append(",\n");
            }
            sb.append(indent).append(indent).append("{\n");
            sb.append(indent).append(indent).append(indent).append("\"id\": \"").append(escapeJson(r.getNodeId())).append("\",\n");
            sb.append(indent).append(indent).append(indent).append("\"host\": \"").append(escapeJson(r.getNodeAddress())).append("\",\n");
            sb.append(indent).append(indent).append(indent).append("\"port\": ").append(r.getNodePort()).append("\n");
            sb.append(indent).append(indent).append("}");
            first = false;
        }
        sb.append("\n").append(indent).append("],\n");

        sb.append(indent).append("\"value\": ");
        if (value != null) {
            String escapedValue = escapeJson(value);
            sb.append("\"").append(escapedValue).append("\"");
        } else {
            sb.append("null");
        }
        sb.append("\n}");

        sendResponse(exchange, sb.toString());
    }

    // Small helper to escape quotes and backslashes for rudimentary JSON safety
    private String escapeJson(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}

class HintedHandoffCommand extends Command {

    private final String surrogateNodeId;
    private final String targetNodeId;
    private final String key;
    private final String value;

    public HintedHandoffCommand(String surrogateNodeId, String targetNodeId, String key, String value) {
        this.surrogateNodeId = surrogateNodeId;
        this.targetNodeId = targetNodeId;
        this.key = key;
        this.value = value;
    }

    @Override
    public void execute(ZeroMQManager zmqManager) {
        zmqManager.sendHintedHandoff(surrogateNodeId, targetNodeId, key, value);
    }
}

class ForwardPutCommand extends Command {

    private final String targetNodeId;
    private final String key;
    private final String value;

    public ForwardPutCommand(String targetNodeId, String key, String value) {
        this.targetNodeId = targetNodeId;
        this.key = key;
        this.value = value;
    }

    @Override
    public void execute(ZeroMQManager zmqManager) {
        zmqManager.sendForwardPut(targetNodeId, key, value, future);
    }
}

class ForwardGetCommand extends Command {

    private final String targetNodeId;
    private final String key;

    public ForwardGetCommand(String targetNodeId, String key) {
        this.targetNodeId = targetNodeId;
        this.key = key;
    }

    @Override
    public void execute(ZeroMQManager zmqManager) {
        zmqManager.sendForwardGet(targetNodeId, key, future);
    }
}
