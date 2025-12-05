package sdle.shopping_list.nodes;

import sdle.shopping_list.CRDT.ShoppingList;
import sdle.shopping_list.database.DatabaseManager;
import sdle.shopping_list.hashring.HashRing;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;
import sdle.shopping_list.nodes.info.HashRingNodeInfo;

import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;


public class HashRingNode {

    private final DatabaseManager db;
    private final HashRing clusterRing;
    private final HashRingNodeInfo hashRingNodeInfo;
    private final Boolean isSeedNode;


    public HashRingNode( HashRingNodeInfo hashRingInfo, String dbPath, HashRing clusterRing, Boolean isSeedNode) {
        this.hashRingNodeInfo = hashRingInfo;
        this.db = new DatabaseManager(dbPath);
        this.clusterRing = clusterRing;
        this.isSeedNode = isSeedNode;
    }

    public HashRingNodeInfo getHashRingNodeInfo() {
        return hashRingNodeInfo;
    }

    /** Starts the node server */
    public void run() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(this.getHashRingNodeInfo().getPort()), 0);
        System.out.println("[INFO] Server running at port " + this.getHashRingNodeInfo().getPort());

        server.createContext("/put", this::handlePutDdebug);
        server.createContext("/replica/put", this::handleReplicaPut);
        server.createContext("/get", this::handleGetdebug);

        server.setExecutor(null); // default executor
        server.start();
    }

     private void handlePutDdebug(HttpExchange exchange) throws IOException {
        try {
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
            System.out.println("Received PUT for key=" + key + " json=" + json);
            if (json.isEmpty()) {
                exchange.sendResponseHeaders(400, -1);
                return;
            }

            ShoppingList clientList = ShoppingList.fromJson(json);
            String existingJson = db.get(key);
            if (existingJson != null) {
                ShoppingList existingList = ShoppingList.fromJson(existingJson);
                existingList.merge(clientList);
                json = existingList.toJson();
            }else{
                ShoppingList existingList = new ShoppingList(clientList.getId(),hashRingNodeInfo.getNodeId().hashCode());
                existingList.merge(clientList);
                json = existingList.toJson();
            }
            db.put(key, json);

            System.out.println("[INFO] Stored key locally: " + key);

            //String finalJson = json;
            //new Thread(() -> replicatePut(key, json)).start();

            sendResponse(exchange, "Stored key=" + key);
            
        } catch (Exception e) {
            e.printStackTrace();
            exchange.sendResponseHeaders(500, -1);
        }

     }

    /** Handles client PUT requests */
    private void handlePut(HttpExchange exchange) throws IOException {
        try {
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
            System.out.println("Received PUT for key=" + key + " json=" + json);
            if (json.isEmpty()) {
                exchange.sendResponseHeaders(400, -1);
                return;
            }

            List<HashRingNodeInfo> preferenceList = clusterRing.getPreferenceList(key);
            Boolean belongsToPreferenceList = preferenceList.contains(this.getHashRingNodeInfo());

            if (belongsToPreferenceList) {
                ShoppingList clientList = ShoppingList.fromJson(json);
                String existingJson = db.get(key);
                if (existingJson != null) {
                    ShoppingList existingList = ShoppingList.fromJson(existingJson);
                    existingList.merge(clientList);
                    json = existingList.toJson();
                }else{
                    ShoppingList existingList = new ShoppingList(clientList.getId(),hashRingNodeInfo.getNodeId().hashCode());
                    existingList.merge(clientList);
                    json = existingList.toJson();
                }
                db.put(key, json);

                System.out.println("[INFO] Stored key locally: " + key);

                String finalJson = json;
                new Thread(() -> replicatePut(key, finalJson)).start();

                sendResponse(exchange, "Stored key=" + key);
            }
        } catch (Exception e) {
            e.printStackTrace();
            exchange.sendResponseHeaders(500, -1);
        }
    }


    /** Handles internal replication PUT requests
     *  This wont be http request in a real system, but for simplicity we use HTTP here
     * */
    private void handleReplicaPut(HttpExchange exchange) throws IOException {
        try {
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

            List<HashRingNodeInfo> preferenceList = clusterRing.getPreferenceList(key);
            Boolean belongsToPreferenceList = preferenceList.contains(this.getHashRingNodeInfo());
            if (belongsToPreferenceList) {
                ShoppingList clientList = ShoppingList.fromJson(json);
                String existingJson = db.get(key);
                if (existingJson != null) {
                    ShoppingList existingList = ShoppingList.fromJson(existingJson);
                    existingList.merge(clientList);
                    json = existingList.toJson();
                }else{
                    ShoppingList existingList = new ShoppingList(clientList.getId(),hashRingNodeInfo.getNodeId().hashCode());
                    existingList.merge(clientList);
                    json = existingList.toJson();
                }
                db.put(key, json);

                System.out.println("[INFO] Replica PUT stored key=" + key);

                sendResponse(exchange, "Replica stored key=" + key);
            } else {
                exchange.sendResponseHeaders(403, -1); // Forbidden, node not responsible
            }
        } catch (Exception e) {
            e.printStackTrace();
            exchange.sendResponseHeaders(500, -1);
        }
    }


    private void handleGetdebug(HttpExchange exchange) throws IOException {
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


        String response = "";
        
            // I am the coordinator for this key
        String value = db.get(key);
        if (value != null) {
            response = value;
        } else {
            exchange.sendResponseHeaders(404, -1);
            return;
        }
    

        sendResponse(exchange, response);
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

        List<HashRingNodeInfo> preferenceList = clusterRing.getPreferenceList(key);

        Boolean belongsToPreferenceList = preferenceList.contains(this.getHashRingNodeInfo());
        String response = "";
        if (belongsToPreferenceList) {
            // I am the coordinator for this key
            String value = db.get(key);
            if (value != null) {
                response = value;
            } else {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
        } else {
            // For now lets just deny if you want to access it go through proxy
            exchange.sendResponseHeaders(404, -1);
            return;
        }

        sendResponse(exchange, response);
    }

    /** Replicates PUT to all other nodes asynchronously */
    private void replicatePut(String key, String json) {
        List<HashRingNodeInfo> replicas = clusterRing.getPreferenceList(key);

        for (HashRingNodeInfo replica : replicas) {
            if (replica.getNodeId().equals(this.getHashRingNodeInfo().getNodeId())) continue; // skip self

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

    private String forwardPutToCoordinator(HashRingNodeInfo coordinator, String key, String json) throws IOException {
        String encKey = URLEncoder.encode(key, StandardCharsets.UTF_8.toString());
        String urlString = "http://" + coordinator.getAddress() + ":" + coordinator.getPort() + "/put?key=" + encKey;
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


    /** Sends HTTP PUT request to another node’s /replica/put endpoint */
    private void sendHttpReplicaPut(HashRingNodeInfo replica, String key, String json) throws IOException {
        String urlString = "http://" + replica.getAddress()+ ":" + replica.getPort() + "/replica/put?key=" + key;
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


}
