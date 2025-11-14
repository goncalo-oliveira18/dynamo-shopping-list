package sdle.shopping_list;

import sdle.shopping_list.hashring.HashRing;
import sdle.shopping_list.nodes.HashRingNode;
import sdle.shopping_list.nodes.ProxyNode;
import sdle.shopping_list.nodes.info.HashRingNodeInfo;
import sdle.shopping_list.nodes.info.ServerNodeInfo;

public class Main {
    public static void main(String[] args) throws Exception {
        if (args.length < 4) {
            System.err.println("Usage: java Main <nodeType> <nodeId> <port> <fullNodeList>");
            System.err.println("nodeType: server | proxy");
            System.err.println("fullNodeList: comma-separated list of nodeId:port for all servers in cluster");
            System.exit(1);
        }

        String nodeType = args[0]; // "server" or "proxy"
        String nodeId = args[1];
        int port = Integer.parseInt(args[2]);
        String[] fullNodeList = args[3].split(",");

        HashRing hashRing = new HashRing();

        // --- Add all servers to the hash ring ---
        for (String nodeInfo : fullNodeList) {
            String[] parts = nodeInfo.split(":");
            if (parts.length != 2) continue;

            String otherNodeId = parts[0];
            int otherPort = Integer.parseInt(parts[1]);
            HashRingNodeInfo info = new HashRingNodeInfo(otherNodeId, 20, 1,"127.0.0.1", otherPort);
            hashRing.addNode(info);
        }

        hashRing.printRing();

        if ("server".equalsIgnoreCase(nodeType)) {
            // Create self node info
            HashRingNodeInfo selfInfo = new HashRingNodeInfo(nodeId, 20, 1,"127.0.0.1", port);

            // Create actual node instance for this server
            HashRingNode selfNode = new HashRingNode(selfInfo, "data_" + nodeId, hashRing);

            System.out.println("[INFO] Starting server node: " + nodeId);
            selfNode.run();

        } else if ("proxy".equalsIgnoreCase(nodeType)) {
            // Create proxy node info (different class, but structurally similar)
            ServerNodeInfo proxyInfo = new ServerNodeInfo(nodeId, "127.0.0.1", port);

            ProxyNode proxyNode = new ProxyNode(proxyInfo, hashRing);

            System.out.println("[INFO] Starting proxy node: " + nodeId);
            proxyNode.run();

        } else {
            System.err.println("Invalid nodeType: " + nodeType + ". Use 'server' or 'proxy'.");
            System.exit(1);
        }
    }
}
