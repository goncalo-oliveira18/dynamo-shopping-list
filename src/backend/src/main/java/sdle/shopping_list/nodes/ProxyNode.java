package sdle.shopping_list.nodes;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;
import sdle.shopping_list.hashring.HashRing;
import sdle.shopping_list.nodes.info.HashRingNodeInfo;
import sdle.shopping_list.nodes.info.ServerNodeInfo;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.URL;

public class ProxyNode {
    private final HashRing clusterRing;
    private final ServerNodeInfo serverNodeInfo;



    public ProxyNode(ServerNodeInfo serverNodeInfo, HashRing clusterRing) {
        this.serverNodeInfo = serverNodeInfo;
        this.clusterRing = clusterRing;
    }

    public ServerNodeInfo getServerNodeInfo(){
        return serverNodeInfo;
    }
    /** Starts the proxy server */
    public void run() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(this.getServerNodeInfo().getPort()), 0);
        System.out.println("[INFO] Proxy server running at port " + this.getServerNodeInfo().getPort());

        server.createContext("/put", this::handlePut);
        server.createContext("/get", this::handleGet);

        server.setExecutor(null); // default executor
        server.start();
    }

    /** Handles PUT requests by forwarding them to the coordinator */
    private void handlePut(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestMethod().equalsIgnoreCase("PUT")) {
            exchange.sendResponseHeaders(405, -1);
            return;
        }
        System.out.println("ola");

        String query = exchange.getRequestURI().getQuery();
        String key = getQueryParam(query, "key");
        if (key == null) {
            exchange.sendResponseHeaders(400, -1);
            return;
        }

        // Read request body
        byte[] body = exchange.getRequestBody().readAllBytes();

        // Find coordinator
        HashRingNodeInfo coordinator = clusterRing.getCoordinator(key);

        if (coordinator == null) {
            exchange.sendResponseHeaders(404, -1);
            return;
        }

        // Forward PUT to coordinator
        String urlString = "http://" + coordinator.getAddress() + ":" + coordinator.getPort() + "/put?key=" + key;
        System.out.println(urlString);
        HttpURLConnection con = (HttpURLConnection) new URL(urlString).openConnection();
        con.setRequestMethod("PUT");
        con.setDoOutput(true);
        con.setRequestProperty("Content-Type", "application/json");
        con.setConnectTimeout(2000);
        con.setReadTimeout(2000);

        try (OutputStream os = con.getOutputStream()) {
            os.write(body);
        }

        int responseCode = con.getResponseCode();
        if (responseCode == 200) {
            String response = readResponse(con);
            sendResponse(exchange, response);
        } else {
            exchange.sendResponseHeaders(responseCode, -1);
        }
        con.disconnect();
    }

    /** Handles GET requests by forwarding them to the coordinator */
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

        // Find coordinator
        HashRingNodeInfo coordinator = clusterRing.getCoordinator(key);
        if (coordinator == null) {
            exchange.sendResponseHeaders(404, -1);
            return;
        }

        // Forward GET to coordinator
        String urlString = "http://" + coordinator.getAddress() + ":" + coordinator.getPort() + "/get?key=" + key;
        HttpURLConnection con = (HttpURLConnection) new URL(urlString).openConnection();
        con.setRequestMethod("GET");
        con.setConnectTimeout(2000);
        con.setReadTimeout(2000);

        int responseCode = con.getResponseCode();
        if (responseCode == 200) {
            String response = readResponse(con);
            sendResponse(exchange, response);
        } else {
            exchange.sendResponseHeaders(responseCode, -1);
        }
        con.disconnect();
    }

    /** Utility: extract query parameter */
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

    /** Utility: send response */
    private void sendResponse(HttpExchange exchange, String response) throws IOException {
        byte[] bytes = response.getBytes();
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    /** Utility: read response from HttpURLConnection */
    private String readResponse(HttpURLConnection con) throws IOException {
        try (InputStream is = con.getInputStream()) {
            return new String(is.readAllBytes(), "UTF-8");
        }
    }
}
