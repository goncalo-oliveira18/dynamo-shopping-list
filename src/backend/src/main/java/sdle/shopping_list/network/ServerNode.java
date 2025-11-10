package sdle.shopping_list.network;

import sdle.shopping_list.database.DatabaseManager;
import sdle.shopping_list.hashring.HashRing;
import sdle.shopping_list.hashring.HashRingNode;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class ServerNode {

    private final HashRingNode nodeInfo;
    private final DatabaseManager db;
    private final HashRing clusterRing;

    public ServerNode(HashRingNode nodeInfo, String dbPath, HashRing clusterRing) {
        this.nodeInfo = nodeInfo;
        this.db = new DatabaseManager(dbPath);
        this.clusterRing = clusterRing;
    }

    /** Starts the node server */
    public void run() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(nodeInfo.getNodePort()), 0);
        System.out.println("[INFO] Server running at port " + nodeInfo.getNodePort());

        server.createContext("/put", this::handlePut);
        server.createContext("/replica/put", this::handleReplicaPut);
        server.createContext("/get", this::handleGet);

        server.setExecutor(null); // default executor
        server.start();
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

        // Read body first (we may forward it to the coordinator)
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

        if (!coordinator.equals(nodeInfo)) {
            // Not the coordinator: forward the PUT to the coordinator node
            System.out.println("[INFO] Forwarding PUT for key=" + key + " to coordinator=" + coordinator.getNodeId());
            try {
                String resp = forwardPutToCoordinator(coordinator, key, json);
                sendResponse(exchange, resp);
            } catch (IOException e) {
                System.err.println("[ERROR] Failed forwarding PUT to coordinator " + coordinator.getNodeId());
                e.printStackTrace();
                exchange.sendResponseHeaders(502, -1);
            }
            return;
        }

        System.out.println("[INFO] PUT received: key=" + key + ", value=" + json);

        // Store locally
        db.put(key, json);
        System.out.println("[INFO] Stored key locally: " + key);

        // Replicate asynchronously
        new Thread(() -> replicatePut(key, json)).start();

        sendResponse(exchange, "Stored key=" + key);
    }

    /** Forwards a client PUT to the coordinator node and returns the coordinator response body */
    private String forwardPutToCoordinator(HashRingNode coordinator, String key, String json) throws IOException {
        String encKey = URLEncoder.encode(key, StandardCharsets.UTF_8.toString());
        String urlString = "http://" + coordinator.getNodeAddress() + ":" + coordinator.getNodePort() + "/put?key=" + encKey;
        URL url = new URL(urlString);

        HttpURLConnection con = (HttpURLConnection) url.openConnection();
        con.setRequestMethod("PUT");
        con.setDoOutput(true);
        con.setRequestProperty("Content-Type", "application/json");
        con.setConnectTimeout(2000);
        con.setReadTimeout(2000);

        try (OutputStream os = con.getOutputStream()) {
            os.write(json.getBytes(StandardCharsets.UTF_8));
        }

        int responseCode = con.getResponseCode();
        if (responseCode == 200) {
            try (var is = con.getInputStream()) {
                return new String(is.readAllBytes(), StandardCharsets.UTF_8);
            }
        } else if (responseCode == 404) {
            throw new IOException("Coordinator returned 404");
        } else {
            throw new IOException("Coordinator responded with status code: " + responseCode);
        }
    }

    /** Handles internal replication PUT requests
     *  This wont be http request in a real system, but for simplicity we use HTTP here
     * */
    private void handleReplicaPut(HttpExchange exchange) throws IOException {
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

        String json = new String(exchange.getRequestBody().readAllBytes());
        if (json.isEmpty()) {
            exchange.sendResponseHeaders(400, -1);
            return;
        }

        // Replica nodes just store data directly
        db.put(key, json);
        System.out.println("[INFO] Replica PUT stored key=" + key);

        sendResponse(exchange, "Replica stored key=" + key);
    }

    /** Handles GET requests */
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

        if (coordinator != null && coordinator.equals(nodeInfo)) {
            // I am the coordinator for this key
            String value = db.get(key);
            if (value != null) {
                response = value;
            } else {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
        } else if (coordinator != null) {
            // Forward GET to coordinator
            try {
                response = forwardGetRequest(coordinator, key);
            } catch (IOException e) {
                exchange.sendResponseHeaders(502, -1);
                return;
            }
        } else {
            exchange.sendResponseHeaders(404, -1);
            return;
        }

        sendResponse(exchange, response);
    }

    /** Forwards GET to coordinator node */
    private String forwardGetRequest(HashRingNode coordinator, String key) throws IOException {
        String urlString = "http://" + coordinator.getNodeAddress() + ":" + coordinator.getNodePort() + "/get?key=" + key;
        URL url = new URL(urlString);

        HttpURLConnection con = (HttpURLConnection) url.openConnection();
        con.setRequestMethod("GET");
        con.setConnectTimeout(2000);
        con.setReadTimeout(2000);

        int responseCode = con.getResponseCode();

        if (responseCode == 200) {
            try (var is = con.getInputStream()) {
                return new String(is.readAllBytes(), "UTF-8");
            }
        } else if (responseCode == 404) {
            throw new IOException("Key not found on coordinator");
        } else {
            throw new IOException("Coordinator responded with status code: " + responseCode);
        }
    }

    /** Replicates PUT to all other nodes asynchronously */
    private void replicatePut(String key, String json) {
        List<HashRingNode> replicas = clusterRing.getPreferenceList(key);

        for (HashRingNode replica : replicas) {
            if (replica.getNodeId().equals(nodeInfo.getNodeId())) continue; // skip self

            new Thread(() -> {
                try {
                    sendHttpReplicaPut(replica, key, json);
                } catch (Exception e) {
                    System.err.println("[ERROR] Failed to replicate key=" + key + " to node " + replica.getNodeId());
                    e.printStackTrace();
                }
            }).start();
        }
    }

    /** Sends HTTP PUT request to another node’s /replica/put endpoint */
    private void sendHttpReplicaPut(HashRingNode replica, String key, String json) throws IOException {
        String urlString = "http://" + replica.getNodeAddress() + ":" + replica.getNodePort() + "/replica/put?key=" + key;
        URL url = new URL(urlString);

        HttpURLConnection con = (HttpURLConnection) url.openConnection();
        con.setRequestMethod("PUT");
        con.setDoOutput(true);
        con.setRequestProperty("Content-Type", "application/json");
        con.setConnectTimeout(2000);
        con.setReadTimeout(2000);

        try (OutputStream os = con.getOutputStream()) {
            os.write(json.getBytes("UTF-8"));
        }

        int responseCode = con.getResponseCode();
        if (responseCode != 200) {
            System.err.println("[WARN] Replication HTTP " + responseCode + " for key=" + key + " to node " + replica.getNodeId());
        } else {
            System.out.println("[INFO] Replicated key=" + key + " to node " + replica.getNodeId());
        }

        con.disconnect();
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
}
