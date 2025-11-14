package sdle.shopping_list;

import java.io.IOException;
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

        HashRingNode seed1 = new HashRingNode("node1", "127.0.0.1", 8000, 150, 1);
        HashRingNode seed2 = new HashRingNode("node2", "127.0.0.1", 8001, 150, 1);
      //  HashRingNode seed3 = new HashRingNode("node3", "127.0.0.1", 8002, 150, 1);
        
        List<HashRingNode> seedNodes = Arrays.asList(seed1, seed2);

        String nodeId = args[0];
        int port = Integer.parseInt(args[1]);

        boolean isSeedNode = false;
        HashRingNode selfNode;
        
        if (nodeId.equals("node1") && port == 8000) {
            isSeedNode = true;
            selfNode = seed1;
        } else if (nodeId.equals("node2") && port == 8001) {
            isSeedNode = true;
            selfNode = seed2;
        } /*else if (nodeId.equals("node3") && port == 8002) {
            isSeedNode = true;
            selfNode = seed3;
        } */else {
            // For non-seed nodes, create a new node with 5 virtual nodes
            selfNode = new HashRingNode(nodeId, "127.0.0.1", port, 5, 1);
        }

        // Create HashRing with replication factor 3
        HashRing hashRing = new HashRing();
        for (HashRingNode seedNode : seedNodes) {
            hashRing.addNode(seedNode);
        }

        // Add self node only if it's not already in the seed nodes
        if (!isSeedNode) {
            hashRing.addNode(selfNode);
        }

        hashRing.printRing();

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

        /* testes do mendes
         // Testing GCounter
        GCounter<String> counter1 = new GCounter<>("Node1");
        GCounter<String> counter2 = new GCounter<>("Node2");

        counter1.increment();
        counter1.increment();
        counter2.increment();

        System.out.println("Counter1 before merge: " + counter1);
        System.out.println("Counter2 before merge: " + counter2);

        counter1.merge(counter2);

        System.out.println("Counter1 after merge: " + counter1);
        System.out.println("Counter2 remains unchanged: " + counter2);

        System.out.println("Total value in Counter1: " + counter1.getValue());
        System.out.println("Total value in Counter2: " + counter2.getValue());

        System.out.println();

        // Testing PNCounter
        PNCounter<String> pnCounter1 = new PNCounter<>("Node1");
        PNCounter<String> pnCounter2 = new PNCounter<>("Node2");

        pnCounter1.increment();
        pnCounter1.increment();
        pnCounter1.decrement();
        pnCounter2.increment();
        pnCounter2.decrement();
        pnCounter2.decrement();

        System.out.println("PNCounter1 before merge: " + pnCounter1);
        System.out.println("PNCounter2 before merge: " + pnCounter2);

        pnCounter1.merge(pnCounter2);

        System.out.println("PNCounter1 after merge: " + pnCounter1);
        System.out.println("PNCounter2 remains unchanged: " + pnCounter2);

        System.out.println("Total value in PNCounter1: " + pnCounter1.getValue());
        System.out.println("Total value in PNCounter2: " + pnCounter2.getValue());

        System.out.println();

        // Testing LWWRegister
        LWWRegister<String> register1 = new LWWRegister<>("InitialValue1");
        LWWRegister<String> register2 = new LWWRegister<>("InitialValue2");

        System.out.println("Register1 before update: " + register1);
        System.out.println("Register2 before update: " + register2);

        // Update values
        register1.set("UpdatedValue1");
        Thread.sleep(10); // Ensure a different timestamp
        register2.set("UpdatedValue2");

        System.out.println("Register1 after update: " + register1);
        System.out.println("Register2 after update: " + register2);

        // Merge registers
        register1.merge(register2);

        System.out.println("Register1 after merge: " + register1);
        System.out.println("Register2 remains unchanged: " + register2);

        System.out.println();

        // Testing ORSet
        ORSet<String> orSet1 = new ORSet<>(1); // replica 1
        ORSet<String> orSet2 = new ORSet<>(2); // replica 2

        // Add elements
        orSet1.add("A"); // Add "A" to orSet1
        orSet1.add("B"); // Add "B" to orSet1
        orSet2.add("B"); // Add "B" to orSet2 (different replica)
        orSet2.add("C"); // Add "C" to orSet2

        // Remove an element
        orSet1.remove("A"); // Remove "A" from orSet1
        orSet2.remove("B"); // Remove "B" from orSet2

        System.out.println("ORSet1 before merge: " + orSet1); // Expected: ORSet1 contains only "B"
        System.out.println("ORSet2 before merge: " + orSet2); // Expected: ORSet2 contains only "C"

        // Merge sets
        orSet1.merge(orSet2);

        System.out.println("ORSet1 after merge: " + orSet1); // Expected: ORSet1 contains "B" and "C"
        System.out.println("ORSet2 remains unchanged: " + orSet2); // Expected: ORSet2 contains "C"

        System.out.println();


        // Testing ORMap
        ORMap<String, String> orMap1 = new ORMap<>(1); // replica 1
        ORMap<String, String> orMap2 = new ORMap<>(2); // replica 2

        // Add key-value pairs
        orMap1.add("Key1", "Value1"); // Add "Key1" -> "Value1" to orMap1
        orMap1.add("Key2", "Value2"); // Add "Key2" -> "Value2" to orMap1
        orMap2.add("Key2", "Value3"); // Add "Key2" -> "Value3" to orMap2 (different value)
        orMap2.add("Key3", "Value4"); // Add "Key3" -> "Value4" to orMap2

        // Remove values
        orMap1.remove("Key1", "Value1"); // Remove "Key1" -> "Value1" from orMap1
        orMap2.remove("Key2", "Value3"); // Remove "Key2" -> "Value3" from orMap2

        System.out.println("ORMap1 before merge: " + orMap1);
        // Expected: ORMap1 contains "Key2" -> "Value2"

        System.out.println("ORMap2 before merge: " + orMap2);
        // Expected: ORMap2 contains "Key3" -> "Value4"

        // Merge maps
        orMap1.merge(orMap2);

        // After merge:
        // - "Key1" should not be in ORMap1 because it was removed in orMap1.
        // - "Key2" should remain in ORMap1 with "Value2" because it wasn’t fully removed.
        // - "Key3" -> "Value4" should be added from orMap2.
        System.out.println("ORMap1 after merge: " + orMap1);
        // Expected: ORMap1 contains "Key2" -> "Value2" and "Key3" -> "Value4"

        System.out.println("ORMap2 remains unchanged: " + orMap2);
        // Expected: ORMap2 contains "Key3" -> "Value4"

        System.out.println();

        // Create two replicas (each with its own replica ID)
        AWSet<String> awSet1 = new AWSet<>(1);
        AWSet<String> awSet2 = new AWSet<>(2);

        // Replica 1 adds X and Y
        awSet1.add("X");
        awSet1.add("Y");

        // Replica 2 adds Y and Z
        awSet2.add("Y");
        awSet2.add("Z");

        // Replica 1 removes X
        awSet1.remove("X");

        // Replica 2 removes Y (its own version)
        awSet2.remove("Y");

        System.out.println("Before merge:");
        System.out.println("AWSet1: " + awSet1); // Expected: contains "Y"
        System.out.println("AWSet2: " + awSet2); // Expected: contains "Z"

        // Merge sets (simulating synchronization between replicas)
        awSet1.merge(awSet2);

        System.out.println("\nAfter merge:");
        System.out.println("AWSet1: " + awSet1);
        System.out.println("AWSet2: " + awSet2);

        // Expected results (Add-Wins semantics):
        // - "X" was removed in awSet1 → gone
        // - "Y" added in awSet1, removed in awSet2 → ADD WINS → stays
        // - "Z" added in awSet2 → merged into awSet1
        // Final: awSet1 = {Y, Z}, awSet2 = {Z}

        // If you want both replicas to converge, merge back:
        awSet2.merge(awSet1);

        System.out.println("\nAfter merging both ways:");
        System.out.println("AWSet1: " + awSet1);
        System.out.println("AWSet2: " + awSet2);

        // Final convergent state: {Y, Z}
         */
    }
}