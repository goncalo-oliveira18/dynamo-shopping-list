package sdle.shopping_list.network;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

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

    /** Starts the node server */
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

    /** Handles client PUT requests */
    private void handlePut(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestMethod().equalsIgnoreCase("PUT")) {
            exchange.sendResponseHeaders(405, -1);
            return;
        }

        String query = exchange.getRequestURI().getQuery();
        String key = getQueryParam(query, "key");

        if (key == null) {
            exchange.sendResponseHeaders(400, -1);
            return;
        }

        String json = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        if (json.isEmpty()) {
            exchange.sendResponseHeaders(400, -1);
            return;
        }

        HashRingNode coordinator = clusterRing.getCoordinator(key);

        if (coordinator == null) {
            exchange.sendResponseHeaders(404, -1);
            return;
        }

        List<HashRingNode> upNodes = gossipManager.getUpNodes();
        boolean coordinatorIsUp = upNodes.stream()
            .anyMatch(n -> n.getNodeId().equals(coordinator.getNodeId()));
        // TODO handle coordinator down case
        if (!coordinatorIsUp) {
            System.err.println("[ERROR] Coordinator " + coordinator.getNodeId() + " is not UP");
            exchange.sendResponseHeaders(503, -1); // Service unavailable
            return;
        }

        if (!coordinator.getNodeId().equals(nodeInfo.getNodeId())) {
            // Not the coordinator: forward to coordinator via ZeroMQ
            System.out.println("[INFO] Forwarding PUT for key=" + key + " to coordinator=" + coordinator.getNodeId());
            try {
                ForwardPutCommand cmd = new ForwardPutCommand(coordinator.getNodeId(), key, json);
                zmqManager.submitCommand(cmd);
                String result = cmd.getFuture().get(5, TimeUnit.SECONDS);
                sendResponse(exchange, result);
            } catch (Exception e) {
                System.err.println("[ERROR] Failed forwarding PUT to coordinator: " + e.getMessage());
                exchange.sendResponseHeaders(502, -1);
            }
            return;
        }

        System.out.println("[INFO] PUT received: key=" + key + ", value=" + json);

        // Store locally
        db.put(key, json);
        System.out.println("[INFO] Stored key locally: " + key);

        // Replicate asynchronously (only to UP nodes) via ZeroMQ
        new Thread(() -> replicatePut(key, json)).start();

        sendResponse(exchange, "Stored key=" + key);
    }

    /** Handles client GET requests */
    private void handleGet(HttpExchange exchange) throws IOException {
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

        HashRingNode coordinator = clusterRing.getCoordinator(key);
        String response;

        if (coordinator != null && coordinator.getNodeId().equals(nodeInfo.getNodeId())) {
            // I am the coordinator for this key
            String value = db.get(key);
            if (value != null) {
                response = value;
            } else {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
        } else if (coordinator != null) {
            // Check if coordinator is UP
            List<HashRingNode> upNodes = gossipManager.getUpNodes();
            boolean coordinatorIsUp = upNodes.stream()
                .anyMatch(n -> n.getNodeId().equals(coordinator.getNodeId()));

            // TODO handle coordinator down case
            if (!coordinatorIsUp) {
                System.err.println("[ERROR] Coordinator " + coordinator.getNodeId() + " is not UP");
                exchange.sendResponseHeaders(503, -1);
                return;
            }

            // Forward GET to coordinator via ZeroMQ
            try {
                ForwardGetCommand cmd = new ForwardGetCommand(coordinator.getNodeId(), key);
                zmqManager.submitCommand(cmd);
                response = cmd.getFuture().get(5, TimeUnit.SECONDS);
            } catch (Exception e) {
                System.err.println("[ERROR] Failed forwarding GET: " + e.getMessage());
                exchange.sendResponseHeaders(502, -1);
                return;
            }
        } else {
            exchange.sendResponseHeaders(404, -1);
            return;
        }

        sendResponse(exchange, response);
    }

    /** Replicates PUT to all UP nodes in preference list using ZeroMQ */
    private void replicatePut(String key, String json) {
        List<HashRingNode> replicas = clusterRing.getPreferenceList(key);
        List<HashRingNode> upNodes = gossipManager.getUpNodes();
        
        int writeQuorum = (clusterRing.getReplicationFactor() / 2) + 1;
        List<CompletableFuture<String>> futures = new ArrayList<>();

        for (HashRingNode replica : replicas) {
            if (replica.getNodeId().equals(nodeInfo.getNodeId())) continue; // skip self

            boolean isUp = upNodes.stream()
                .anyMatch(n -> n.getNodeId().equals(replica.getNodeId()));
            if (!isUp) {
                HashRingNode surrogate = findSurrogateNode(replica);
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
    /** Finds a surrogate node for hinted handoff */
    private HashRingNode findSurrogateNode(HashRingNode failedNode) {
        List<HashRingNode> upNodes = gossipManager.getUpNodes();
        if (upNodes.isEmpty()) return null;
                // Convert upNodes to a Set for faster lookup
        Set<String> upNodeIds = upNodes.stream()
            .map(HashRingNode::getNodeId)
            .collect(Collectors.toSet());
        
        HashRingNode candidate = clusterRing.getNextHashRingNode(failedNode);
        while (candidate != null) {
            if (upNodeIds.contains(candidate.getNodeId())) {
                return candidate;
            }
            candidate = clusterRing.getNextHashRingNode(candidate);
        }
        
        return null;
    }

    /** Graceful shutdown */
    public void shutdown() {
        System.out.println("[INFO] Shutting down node " + nodeInfo.getNodeId());
        zmqManager.shutdown();
        gossipManager.shutdown();
        db.close();
    }

    /** Utility: send response */
    private void sendResponse(HttpExchange exchange, String response) throws IOException {
        exchange.sendResponseHeaders(200, response.getBytes().length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(response.getBytes());
        }
    }

    /** Utility: extract query param */
    private String getQueryParam(String query, String key) {
        if (query == null) return null;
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


    /** Debug handler: returns key hash, coordinator, replication list and performs GET */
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
            if (coordinator != null && r.getNodeId().equals(coordinator.getNodeId())) continue;
            if (!first) sb.append(",\n");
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
        System.out.println("[HANDOFF] Storing key=" + key + " at surrogate " + surrogateNodeId + " for target " + targetNodeId);
        // ZMQ manager will send HINTED_HANDOFF message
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



