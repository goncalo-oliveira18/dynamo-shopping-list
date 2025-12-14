package sdle.shopping_list.network;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import sdle.shopping_list.CRDT.ShoppingList;
import sdle.shopping_list.database.DatabaseManager;
import sdle.shopping_list.gossip.GossipManager;
import sdle.shopping_list.gossip.MembershipEntry;
import sdle.shopping_list.gossip.MembershipState;
import sdle.shopping_list.hashring.HashRing;
import sdle.shopping_list.hashring.HashRingNode;
import sdle.shopping_list.network.command.ForwardGetCommand;
import sdle.shopping_list.network.command.ForwardPutCommand;

public class ServerNode {

    private final HashRingNode nodeInfo;
    private final DatabaseManager db;
    private HashRing clusterRing;
    private Map<String, MembershipEntry> membershipTable;
    private final GossipManager gossipManager;
    private final ZeroMQManager zmqManager;

    // Lock object for synchronizing local DB writes to prevent lost updates
    private final Object localWriteLock = new Object();

    public ServerNode(HashRingNode nodeInfo, String dbPath, List<HashRingNode> seedNodes) {
        this.nodeInfo = nodeInfo;
        this.db = new DatabaseManager(dbPath);
        this.initializeClusterRingAndMembership(seedNodes);
        this.gossipManager = new GossipManager(nodeInfo, db, clusterRing, membershipTable);
        this.zmqManager = new ZeroMQManager(nodeInfo, db, clusterRing, gossipManager);
        this.gossipManager.setZmqManager(zmqManager);
    }

    /**
     * Initializes the cluster hash ring and membership table.
     */
    private void initializeClusterRingAndMembership(List<HashRingNode> seedNodes) {
        this.membershipTable = new java.util.concurrent.ConcurrentHashMap<>();
        this.clusterRing = new HashRing();
        Map<String, String> storedMembershipTable = db.listMembership();
        for (Map.Entry<String, String> entry : storedMembershipTable.entrySet()) {
            String nodeId = entry.getKey();
            String json = entry.getValue();
            MembershipEntry membershipEntry = MembershipEntry.fromJson(json);
            if (membershipEntry.getState() != MembershipState.DOWN && membershipEntry.getState() != MembershipState.LEAVING) {
                if (membershipEntry.getNode().getNodeId().equals(nodeInfo.getNodeId())) {
                    membershipEntry.setHeartbeat(0);
                    membershipTable.put(nodeId, membershipEntry);

                } else {
                    membershipEntry.setHeartbeat(0);
                    // we need to contact it to get latest state
                    membershipEntry.setState(MembershipState.LOADED_FROM_DB);
                    membershipTable.put(nodeId, membershipEntry);
                }
            }
        }
        if (!membershipTable.containsKey(nodeInfo.getNodeId())) {
            MembershipEntry selfEntry = new MembershipEntry(nodeInfo, MembershipState.UP, 0, clusterRing.generateNodeHashes(nodeInfo));
            membershipTable.put(nodeInfo.getNodeId(), selfEntry);
        }
        for (HashRingNode seed : seedNodes) {
            if (!membershipTable.containsKey(seed.getNodeId())) {

                MembershipEntry entry = new MembershipEntry(seed, MembershipState.LOADED_FROM_DB, 0, new ArrayList<>());
                membershipTable.put(seed.getNodeId(), entry);
            }
        }
        persistMembership();
        clusterRing.syncRingWithMembership(membershipTable);

    }

    /**
     * Persist current membership state to database.
     */
    private void persistMembership() {
        for (Map.Entry<String, MembershipEntry> entry : membershipTable.entrySet()) {
            db.putMembership(entry.getKey(), entry.getValue().toJson());
        }
    }

    /**
     * Starts the node server
     */
    public void run() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(nodeInfo.getNodePort()), 0);
        System.out.println("[INFO] Server running at port " + nodeInfo.getNodePort());

        // Thread pool for concurrent request handling
        server.setExecutor(Executors.newCachedThreadPool());

        // HTTP endpoints for client requests\
        // PUT endpoint basically updates shopping list CRDTs with clients
        server.createContext("/put", this::handlePut);

        // GET endpoint retrieves shopping list CRDTs for clients
        server.createContext("/get", this::handleGet);

        server.createContext("/debug/get", this::handleDebugGet);

        // Endpoint to get healthy nodes for clients to use as safe nodes
        server.createContext("/nodes/healthy", this::handleHealthyNodes);

        // Explicit shutdown endpoint
        server.createContext("/shutdown", this::handleShutdown);

        // Start the HTTP server in a background thread
        new Thread(server::start).start();

        // Start ZeroMQ manager for all inter-node communication
        zmqManager.start();
    }

    /**
     * Returns a small, shuffled list of currently UP nodes for clients to use
     * as safe seeds. Example response:
     * [{"id":"node1","host":"127.0.0.1","port":8000}, ...]
     */
    private void handleHealthyNodes(HttpExchange exchange) throws IOException {
        addCorsHeaders(exchange);

        if (exchange.getRequestMethod().equalsIgnoreCase("OPTIONS")) {
            exchange.sendResponseHeaders(204, -1);
            return;
        }

        if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
            exchange.sendResponseHeaders(405, -1);
            return;
        }

        List<HashRingNode> up = gossipManager.getUpNodes();
        if (up == null) {
            up = new ArrayList<>();
        }
        List<HashRingNode> copy = new ArrayList<>(up);
        Collections.shuffle(copy);

        int limit = Math.min(3, copy.size());
        StringBuilder sb = new StringBuilder();
        sb.append("[");
        for (int i = 0; i < limit; i++) {
            HashRingNode n = copy.get(i);
            if (i > 0) {
                sb.append(",");
            }
            sb.append("{\"id\":\"").append(escapeJson(n.getNodeId())).append("\",")
                    .append("\"host\":\"").append(escapeJson(n.getNodeAddress())).append("\",")
                    .append("\"port\":").append(n.getNodePort()).append("}");
        }
        sb.append("]");

        sendResponse(exchange, sb.toString());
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
     * Key insight: Any node in the preference list can handle writes, not just
     * the coordinator. The coordinator is simply the preferred first choice for
     * forwarding.
     *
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

            addCoordinatorHeader(exchange, key);

            String json = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            System.out.println("[INFO] Received PUT for key=" + key);

            if (json.isEmpty()) {
                exchange.sendResponseHeaders(400, -1);
                return;
            }

            List<HashRingNode> preferenceList = clusterRing.getPreferenceList(key);

            boolean iAmInPreferenceList = preferenceList.stream()
                    .anyMatch(r -> r.getNodeId().equals(nodeInfo.getNodeId()));

            if (iAmInPreferenceList) {
                String finalJson;

                // Synchronize local read-merge-write to prevent lost updates
                synchronized (localWriteLock) {
                    ShoppingList clientList = ShoppingList.fromJson(json);
                    System.out.println("[DEBUG] Merging incoming list: ");
                    String existingJson = db.get(key);
                    System.out.println("[DEBUG] Existing JSON for key=" + key);
                    if (existingJson != null) {
                        System.out.println("[DEBUG] Merging with existing list.");
                        ShoppingList existingList = ShoppingList.fromJson(existingJson);
                        existingList.merge(clientList);
                        finalJson = existingList.toJson();
                        System.out.println("[DEBUG] Merged list");
                    } else {
                        System.out.println("[DEBUG] No existing list, storing new list.");
                        ShoppingList existingList = new ShoppingList(clientList.getId(), nodeInfo.getNodeId().hashCode());
                        existingList.merge(clientList);
                        finalJson = existingList.toJson();
                        System.out.println("[DEBUG] Stored new list");
                    }
                    db.put(key, finalJson);
                }

                System.out.println("[INFO] PUT received: key=" + key );
                System.out.println("[INFO] Stored key locally: " + key);

                // Wait for replication quorum before responding (W=3)
                try {
                    zmqManager.replicateToPreferenceList(key, finalJson, null, null)
                            .get(5, TimeUnit.SECONDS);
                } catch (InterruptedException | ExecutionException | TimeoutException e) {
                    System.err.println("[WARN] Replication did not complete within timeout: " + e.getMessage());
                    // Still respond OK since local write succeeded
                }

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
     * * Strategy: Read One (R=1) + Async Read Repair (Eventual Consistency).
     *
     * Current behaviour:
     * 1. Response Phase (Prioritizing High Availability & Low Latency):
     * - If this node is in the preference list: Reads the local value immediately.
     * - If this node is NOT in the preference list (Proxy): Forwards the GET to the 
     * first available UP replica in the preference list via ZeroMQ.
     * - Returns the value to the client immediately without waiting for other replicas.
     * - Returns 404 if the key is not found, or 503 if no replicas are reachable.
     * * 2. Repair Phase (Background / Fire-and-Forget):
     * - After responding to the client, triggers an asynchronous Read Repair task.
     * - Contacts all UP replicas in the preference list to fetch their versions.
     * - Merges all versions using CRDT logic.
     * - If inconsistencies are found, updates the local database and sends the 
     * merged result back to outdated replicas.
     *
     * Key insight: Any node can serve as the Coordinator. We prioritize returning *some* version
     * of the data quickly (AP design) and rely on the background repair process to ensure
     * that all replicas eventually converge to the same state.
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
        addCoordinatorHeader(exchange, key);
        List<HashRingNode> preferenceList = clusterRing.getPreferenceList(key);

        // Check if I am in the preference list
        boolean iAmInPreferenceList = preferenceList.stream()
                .anyMatch(r -> r.getNodeId().equals(nodeInfo.getNodeId()));

        // Read phase (R=1) - High Availability
        // Returning data to the client as fast as possible is the priority
        String valueToReturn = null;
        if (iAmInPreferenceList) {
            // I can handle this read directly - return local value
            valueToReturn = db.get(key);
        } else {
            // I'm not in preference list - forward to nodes that are
            // Try coordinator first (preferenceList[0]) (if UP), then fall back to other replicas
            List<HashRingNode> upNodes = gossipManager.getUpNodes();
            for (HashRingNode replica : preferenceList) {
                boolean isUp = upNodes.stream().anyMatch(n -> n.getNodeId().equals(replica.getNodeId()));
                if (isUp) {
                    try {
                        ForwardGetCommand cmd = new ForwardGetCommand(replica.getNodeId(), key);
                        zmqManager.submitCommand(cmd);
                        // Wait for response (BLOCKING for the client, but fast)
                        valueToReturn = cmd.getFuture().get(2, TimeUnit.SECONDS);
                        break;
                    } catch (Exception e) {
                        System.err.println("[WARN] Proxy GET failed for node " + replica.getNodeId());
                    }
                }
            }
            if (valueToReturn == null) {
                // All nodes in preference list failed
                exchange.sendResponseHeaders(503, -1);
                return;
            }
        }

        if (valueToReturn != null && !valueToReturn.equals("NOT_FOUND")) {
            sendResponse(exchange, valueToReturn);
        } else {
            exchange.sendResponseHeaders(404, -1);
        }

        // Repair phase (Background / Fire-and-Forget)
        // This ensures Eventual Consistency without slowing down the client.
        if (valueToReturn != null) {
            final String referenceValue = valueToReturn;
            // Run asynchronously so we don't block the HTTP thread
            CompletableFuture.runAsync(() -> {
                triggerReadRepair(key, referenceValue, preferenceList);
            });
        }
    }

    /**
     * Contacts all UP replicas, merges their versions, and updates ONLY the
     * nodes that are out of sync.
     */
    private void triggerReadRepair(String key, String localJson, List<HashRingNode> preferenceList) {
        List<HashRingNode> upNodes = gossipManager.getUpNodes();

        try {
            // Initialize the "Master" list
            ShoppingList mergedList = ShoppingList.fromJson(localJson);

            // Map to track what each node currently has
            // Key: NodeId, Value: The JSON string they returned (or "NOT_FOUND")
            Map<String, String> nodeVersions = new java.util.HashMap<>();

            // If I am a replica, record my own version
            if (preferenceList.stream().anyMatch(r -> r.getNodeId().equals(nodeInfo.getNodeId()))) {
                nodeVersions.put(nodeInfo.getNodeId(), localJson);
            }

            // Gather versions from all OTHER replicas
            for (HashRingNode replica : preferenceList) {
                String nodeId = replica.getNodeId();
                if (nodeId.equals(nodeInfo.getNodeId())) {
                    continue;
                }

                boolean isUp = upNodes.stream().anyMatch(n -> n.getNodeId().equals(nodeId));
                if (!isUp) {
                    continue;
                }

                try {
                    ForwardGetCommand cmd = new ForwardGetCommand(nodeId, key);
                    zmqManager.submitCommand(cmd);
                    String remoteJson = cmd.getFuture().get(1, TimeUnit.SECONDS); // 1s timeout

                    if (remoteJson != null && !remoteJson.equals("NOT_FOUND")) {
                        nodeVersions.put(nodeId, remoteJson);
                        ShoppingList remoteList = ShoppingList.fromJson(remoteJson);
                        mergedList.merge(remoteList);
                    } else {
                        nodeVersions.put(nodeId, "NOT_FOUND");
                    }
                } catch (Exception e) {
                    // Node timed out or failed, skip it for this repair cycle
                }
            }

            // Calculate the final "Truth"
            String fixedJson = mergedList.toJson();

            // Selective Update: Only send to nodes that don't have this exact state
            for (HashRingNode replica : preferenceList) {
                String nodeId = replica.getNodeId();
                String knownVersion = nodeVersions.get(nodeId);

                // If we didn't get a response from them (not in map), we can't repair them safely
                // (or maybe they are down). Skip.
                if (knownVersion == null && !nodeId.equals(nodeInfo.getNodeId())) {
                    continue;
                }

                // Check if they need repair
                // We repair if:
                // a) They said "NOT_FOUND" but we have data
                // b) Their JSON string is physically different from the merged result
                
                boolean needsRepair = true;
                if(!"NOT_FOUND".equals(knownVersion)){
                    ShoppingList shoppingListKnown = ShoppingList.fromJson(knownVersion);
                    ShoppingList shoppingListFixed = ShoppingList.fromJson(fixedJson);
                    shoppingListKnown.merge(shoppingListFixed);
                    if(shoppingListKnown.toJson().equals(knownVersion)){ // no changes after merge
                        needsRepair = false;
                    }
                }

                if (needsRepair) {
                    if (nodeId.equals(nodeInfo.getNodeId())) {
                        // Repair Myself
                        System.out.println("[INFO] Read Repair: Updating SELF for key=" + key);
                        synchronized (localWriteLock) {
                            db.put(key, fixedJson);
                        }
                    } else {
                        // Repair Remote
                        boolean isUp = upNodes.stream().anyMatch(n -> n.getNodeId().equals(nodeId));
                        if (isUp) {
                            System.out.println("[INFO] Read Repair: Sending fix to " + nodeId + " for key=" + key);
                            zmqManager.sendPutReplica(nodeId, key, fixedJson);
                        }
                    }
                }
            }

        } catch (Exception e) {
            System.err.println("[WARN] Read Repair failed: " + e.getMessage());
        }
    }

    /**
     * Handles explicit node removal (Dynamo "Permanent Departure").
     */
    private void handleShutdown(HttpExchange exchange) throws IOException {
        // (Only allow POST)
        if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) {
            exchange.sendResponseHeaders(405, -1); // Method Not Allowed
            return;
        }

        System.out.println("[ADMIN] Received manual shutdown command.");

        String response = "Node is initiating graceful shutdown...";
        sendResponse(exchange, response);

        // Stop the HTTP server to reject new incoming client requests
        exchange.getHttpContext().getServer().stop(1);

        // Trigger the shutdown logic in a separate thread
        // to allow the current HTTP thread to finish cleanly.
        new Thread(() -> {
            try {
                // Give the HTTP response a moment to flush to the network
                Thread.sleep(100);

                this.shutdown();

                System.out.println("[INFO] Node shutdown complete. Exiting process.");
                System.exit(0);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        }).start();
    }

    /**
     * Graceful shutdown
     */
    public void shutdown() {
        System.out.println("[INFO] Shutting down node " + nodeInfo.getNodeId());

        // Stop accepting new logic
        gossipManager.shutdown();

        // Dump held handoffs to neighbors
        zmqManager.migrateStoredHandoffs();

        // Say Goodbye
        zmqManager.sendShutdownGossip();

        // Cleanup
        try {
            Thread.sleep(500);
        } catch (Exception e) {
        }
        zmqManager.shutdown();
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
        exchange.getResponseHeaders().set("Access-Control-Expose-Headers", "X-Coordinator-Address, X-Coordinator-Port");
    }

    /**
     * Utility: include coordinator info so clients can route directly next time
     */
    private void addCoordinatorHeader(HttpExchange exchange, String key) {
        HashRingNode coordinator = clusterRing.getCoordinator(key);
        if (coordinator != null) {
            exchange.getResponseHeaders().set("X-Coordinator-Address", coordinator.getNodeAddress());
            exchange.getResponseHeaders().set("X-Coordinator-Port", String.valueOf(coordinator.getNodePort()));
        }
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
     * NOTE: This handler is for debugging and development purposes only. It is
     * not production-grade code and is intended to help verify correctness and
     * cluster state during development.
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
        // 1. Identification
        HashRingNode coordinator = clusterRing.getCoordinator(key);
        List<HashRingNode> replicas = clusterRing.getPreferenceList(key);

        // 2. Local Check
        boolean iAmInPreferenceList = replicas.stream()
                .anyMatch(r -> r.getNodeId().equals(nodeInfo.getNodeId()));

        String value = null;
        String sourceNode = null; // Debug info: who actually gave us the data?

        if (iAmInPreferenceList) {
            value = db.get(key);
            sourceNode = "local (" + nodeInfo.getNodeId() + ")";
        } else {
            List<HashRingNode> upNodes = gossipManager.getUpNodes();
            boolean valueFound = false;

            // Loop through replicas (Coordinator is usually at index 0)
            for (HashRingNode replica : replicas) {
                boolean isUp = upNodes.stream()
                        .anyMatch(n -> n.getNodeId().equals(replica.getNodeId()));

                if (isUp) {
                    try {
                        System.out.println("[DEBUG] DebugGet: Trying to fetch from " + replica.getNodeId());
                        ForwardGetCommand cmd = new ForwardGetCommand(replica.getNodeId(), key);
                        zmqManager.submitCommand(cmd);
                        // Wait for response
                        value = cmd.getFuture().get(2, TimeUnit.SECONDS);
                        valueFound = true;
                        sourceNode = "remote (" + replica.getNodeId() + ")";
                        break; // Success! We got the data.
                    } catch (InterruptedException | ExecutionException | TimeoutException e) {
                        System.err.println("[WARN] DebugGet: Failed to fetch from " + replica.getNodeId() + ". Trying next...");
                        // Continue to next node in loop
                    }
                }
            }

            if (!valueFound) {
                // If we iterated everyone and failed, then we return error
                exchange.sendResponseHeaders(503, -1);
                return;
            }
        }

        // 4. Build JSON Response
        String indent = "  ";
        StringBuilder sb = new StringBuilder();
        sb.append("{\n");
        sb.append(indent).append("\"key\": \"").append(escapeJson(key)).append("\",\n");

        // Add Source info (Useful for debugging!)
        sb.append(indent).append("\"fetched_from\": \"").append(escapeJson(sourceNode)).append("\",\n");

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
