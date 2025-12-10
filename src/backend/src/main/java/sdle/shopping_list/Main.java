package sdle.shopping_list;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import sdle.shopping_list.hashring.HashRing;
import sdle.shopping_list.hashring.HashRingNode;
import sdle.shopping_list.network.ServerNode;


public class Main {
    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("Usage: java Main <nodeId> <port>");
            System.exit(1);
        }

        // three seed nodes
        HashRingNode seed1 = new HashRingNode("node1", "127.0.0.1", 8000, 150, 1);
        HashRingNode seed2 = new HashRingNode("node2", "127.0.0.1", 8001, 150, 1);
        HashRingNode seed3 = new HashRingNode("node3", "127.0.0.1", 8002, 150, 1);

        List<HashRingNode> seedNodes = Arrays.asList(seed1, seed2, seed3);

        String nodeId = args[0];
        int port = Integer.parseInt(args[1]);

        boolean isSeedNode = false;
        HashRingNode selfNode = null;

        for (HashRingNode seed : seedNodes) {
            if (seed.getNodeId().equals(nodeId) && seed.getNodePort() == port) {
                isSeedNode = true;
                selfNode = seed;
                break;
            }
        }

        // If not a seed, create a new node definition
        if (selfNode == null) {
            selfNode = new HashRingNode(nodeId, "127.0.0.1", port, 150, 1);
        }

        // Create HashRing with replication factor 3 (just means preference list size is 3)
        HashRing hashRing = new HashRing();
        List<HashRingNode> initialNodes = new ArrayList<>(seedNodes);
        if(!isSeedNode) {
            initialNodes.add(selfNode);
        }

        hashRing.updateNodes(initialNodes);
        hashRing.printRing();

        // data_<nodeId> as dir used by rocksdb
        ServerNode server = new ServerNode(selfNode, "data_" + nodeId, hashRing, seedNodes);
        try {
            System.out.println("Starting node: " + nodeId + " on port " + port + (isSeedNode ? " (SEED NODE)" : ""));
            server.run();

            // Add shutdown hook for graceful shutdown
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                System.out.println("\nShutdown signal received...");
                server.shutdown();
            }));

            // Keep the main thread alive
            Thread.currentThread().join();

        } catch (IOException | InterruptedException e) {
            System.err.println("Error starting node: " + e.getMessage());
        }
    }
}