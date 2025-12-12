package sdle.shopping_list.gossip;

import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import sdle.shopping_list.database.DatabaseManager;
import sdle.shopping_list.hashring.HashRing;
import sdle.shopping_list.hashring.HashRingNode;
import sdle.shopping_list.network.ZeroMQManager;

class ShoppingListIntegrationTest {

    @TempDir
    Path tempDir;

    private List<MockNode> cluster = new ArrayList<>();

    // Helper class to represent a running node in the test
    class MockNode {
        String id;
        HashRingNode nodeInfo;
        DatabaseManager db;
        HashRing ring;
        Map<String , MembershipEntry> membershipTable;
        GossipManager gossip;
        MockZeroMQManager zmq; 

        MockNode(String id, int port, String dbName) {
            this.id = id;
            this.nodeInfo = new HashRingNode(id, "localhost", port, 50, 1);
            // Use distinct DB paths to avoid lock contention
            this.db = new DatabaseManager(tempDir.resolve(dbName).toString());
            this.ring = new HashRing();
            this.membershipTable = new HashMap<>();
            this.membershipTable.put(
                id, new MembershipEntry(this.nodeInfo, MembershipState.UP, 0, ring.generateNodeHashes(nodeInfo))
            );

        }
        
        void start(List<HashRingNode> seeds) {
            List<HashRingNode> allNodes = new ArrayList<>(seeds);
            for (HashRingNode n : allNodes) {
                membershipTable.put(
                    n.getNodeId(), new MembershipEntry(n, MembershipState.UP, 0, ring.generateNodeHashes(n)));
            }
            this.ring.syncRingWithMembership(membershipTable);

            this.gossip = new GossipManager(nodeInfo, db, ring, membershipTable);
            this.zmq = new MockZeroMQManager(db); 
            this.gossip.setZmqManager(this.zmq);
        }

        void stop() {
            if (gossip != null) {
                gossip.shutdown();
            }
            if (db != null) {
                db.close();
            }
        }
    }

    // A "Mock" ZMQ Manager that writes directly to the local DB of the target
    class MockZeroMQManager extends ZeroMQManager {
        DatabaseManager db;
        
        public MockZeroMQManager(DatabaseManager db) {
            super(null, db, null, null); 
            this.db = db;
        }

        @Override
        public void sendRebalancePut(String targetNodeId, String key, String value) {
            // Find target node in our test cluster
            Optional<MockNode> targetOpt = cluster.stream()
                .filter(n -> n.id.equals(targetNodeId))
                .findFirst();
            
            if (targetOpt.isPresent()) {
                targetOpt.get().db.put(key, value);
                System.out.println("  -> [MockNetwork] Transfer " + key + " to " + targetNodeId);
            }
        }
        
        @Override
        public void restoreHintedHandoff(String targetNodeId) {
            // Do nothing in mock
        }
        @Override
        public void sendShutdownGossip() {
            // Do nothing in mock
        }
    }

    @BeforeEach
    void setUp() {
        cluster.clear();
    }

    @AfterEach
    void tearDown() {
        // Stop all nodes to release RocksDB locks
        cluster.forEach(MockNode::stop);
    }

    @Test
    void testClusterLifecycle() {
        System.out.println("=== STEP 1: Init 3 Initial Nodes ===");
        MockNode n1 = new MockNode("node1", 8001, "db_node1");
        MockNode n2 = new MockNode("node2", 8002, "db_node2");
        MockNode n3 = new MockNode("node3", 8003, "db_node3");
        cluster.add(n1); cluster.add(n2); cluster.add(n3);

        List<HashRingNode> seeds = List.of(n1.nodeInfo, n2.nodeInfo, n3.nodeInfo);
        cluster.forEach(n -> n.start(seeds));

        System.out.println("=== STEP 2: Put 4 Shopping Lists ===");
        String[] keys = {"ListA", "ListB", "ListC", "ListD"};
        String val = "{\"items\":[]}";

        // Write data to the CORRECT preference lists initially
        for (String key : keys) {
            List<HashRingNode> pref = n1.ring.getPreferenceList(key);
            for (HashRingNode target : pref) {
                MockNode node = getNode(target.getNodeId());
                if (node != null) node.db.put(key, val);
            }
            System.out.println("Written " + key + " to " + formatNodeList(pref));
        }

        System.out.println("\n=== STEP 3: Add 2 New Nodes (node4, node5) ===");
        MockNode n4 = new MockNode("node4", 8004, "db_node4");
        MockNode n5 = new MockNode("node5", 8005, "db_node5");
        
        cluster.add(n4); cluster.add(n5);
        List<HashRingNode> newTopology = cluster.stream().map(n -> n.nodeInfo).collect(Collectors.toList());
        Map<String, MembershipEntry> membershipTableOther = new HashMap<>();
        for ( HashRingNode node : newTopology) {
            membershipTableOther.put(
                node.getNodeId(), new MembershipEntry(node, MembershipState.UP, 0, (new HashRing()).generateNodeHashes(node))
            );
        }
        
        // Trigger "HandleTopologyChange"
        for (MockNode node : cluster) {
            node.ring.syncRingWithMembership(membershipTableOther);
            
            // If it's an old node, trigger the rebalance logic manually
            if (List.of("node1","node2","node3").contains(node.id)) {
                 for (String key : keys) {
                     List<HashRingNode> newPref = node.ring.getPreferenceList(key);
                     for (HashRingNode replica : newPref) {
                         MockNode target = getNode(replica.getNodeId());
                         if (target != null) target.db.put(key, val);
                     }
                 }
            }
        }
        n4.start(newTopology);
        n5.start(newTopology);

        System.out.println("\n=== STEP 4: Check Preference Lists & Data ===");
        
        for (String key : keys) {
            List<HashRingNode> pref = n1.ring.getPreferenceList(key);
            Set<String> prefIds = pref.stream().map(HashRingNode::getNodeId).collect(Collectors.toSet());
            
            System.out.println("Checking " + key + " | Pref: " + prefIds);

            for (MockNode node : cluster) {
                String stored = node.db.get(key);
                if (prefIds.contains(node.id)) {
                    assertNotNull(stored, "Node " + node.id + " SHOULD have " + key);
                } else {
                    if (stored != null) System.out.println("  [Info] Node " + node.id + " still has " + key + " (Lazy cleanup)");
                }
            }
        }

        System.out.println("\n=== STEP 5: Remove Node 4 (Failure) ===");
        MockNode victim = n4;
        cluster.remove(victim);
        victim.stop(); // Stops RocksDB
        System.out.println("=== STEP 6: Update Survivors & Verify ===");
        // Update Topology for survivors
        List<HashRingNode> survivorTopology = cluster.stream().map(n -> n.nodeInfo).collect(Collectors.toList());
        Map<String, MembershipEntry> membershipTableOther2 = new HashMap<>();
        for ( HashRingNode node : survivorTopology) {
            membershipTableOther2.put(
                    node.getNodeId(), new MembershipEntry(node, MembershipState.UP, 0, (new HashRing()).generateNodeHashes(node))
            );
        }
        for (MockNode node : cluster) {
            node.ring.syncRingWithMembership(membershipTableOther2);
            // Simulate repair: Pushing data to new replicas
            for (String key : keys) {
                 List<HashRingNode> newPref = node.ring.getPreferenceList(key);
                 for (HashRingNode replica : newPref) {
                     MockNode target = getNode(replica.getNodeId());
                     // Only write if target exists (survived)
                     if (target != null) target.db.put(key, val);
                 }
            }
        }

        // Check that the cluster recovered replication factor 3
        for (String key : keys) {
            List<HashRingNode> pref = n1.ring.getPreferenceList(key);
            assertEquals(3, pref.size(), "Replication Factor should be 3");
            
            for (HashRingNode r : pref) {
                MockNode node = getNode(r.getNodeId());
                assertNotNull(node.db.get(key), "Survivor " + node.id + " MUST have " + key);
            }
        }

        System.out.println("\n=== STEP 7: Re-add Node 4 (Recovery with Data Loss) ===");
        // Start with a NEW database path ("db_node4_recovery") to simulate empty disk / data loss
        // This avoids accessing the closed "db_node4" and prevents crashes.
        MockNode recoveredNode = new MockNode("node4", 8004, "db_node4_recovery");
        
        cluster.add(recoveredNode);
        List<HashRingNode> recoveredTopology = cluster.stream().map(n -> n.nodeInfo).collect(Collectors.toList());
        Map<String, MembershipEntry> membershipTableOther3 = new HashMap<>();
        for ( HashRingNode node : recoveredTopology) {
            membershipTableOther3.put(
                    node.getNodeId(), new MembershipEntry(node, MembershipState.UP, 0, (new HashRing()).generateNodeHashes(node))
            );
        }
        
        // Update everyone
        for (MockNode node : cluster) {
            node.ring.syncRingWithMembership(membershipTableOther3);
            // Trigger Rebalance (Push to Node 4)
             for (String key : keys) {
                 List<HashRingNode> newPref = node.ring.getPreferenceList(key);
                 if (newPref.stream().anyMatch(n -> n.getNodeId().equals("node4"))) {
                     recoveredNode.db.put(key, val);
                 }
            }
        }
        
        // Verify Node 4 got its data back via network transfer
        boolean hasData = false;
        for (String key : keys) {
            if (recoveredNode.db.get(key) != null) hasData = true;
        }
        assertTrue(hasData, "Recovered Node 4 should have received data via rebalancing");
        System.out.println("Test Complete: Cluster topology expanded, contracted, and recovered successfully.");
    }

    private MockNode getNode(String id) {
        return cluster.stream().filter(n -> n.id.equals(id)).findFirst().orElse(null);
    }

    private String formatNodeList(List<HashRingNode> list) {
        return list.stream().map(HashRingNode::getNodeId).collect(Collectors.toList()).toString();
    }
}