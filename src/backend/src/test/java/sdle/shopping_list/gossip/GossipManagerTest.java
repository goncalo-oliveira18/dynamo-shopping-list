package sdle.shopping_list.gossip;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import sdle.shopping_list.database.DatabaseManager;
import sdle.shopping_list.hashring.HashRing;
import sdle.shopping_list.hashring.HashRingNode;

class GossipManagerTest {

    @TempDir
    Path tempDir;

    private DatabaseManager db;
    private HashRing hashRing;
    private GossipManager gossipManager;
    private HashRingNode selfNode;

    @BeforeEach
    void setUp() {
        String dbPath = tempDir.resolve("test.db").toString();
        db = new DatabaseManager(dbPath);
        hashRing = new HashRing();
        
        selfNode = new HashRingNode("node1", "localhost", 8080, 3, 1);
    }

    @AfterEach
    void tearDown() {
        if (gossipManager != null) {
            gossipManager.shutdown();
        }
        if (db != null) {
            db.close();
        }
    }

    @Test
    void testInitializationWithNoSeeds() {
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        Map<String, MembershipEntry> membership = gossipManager.getMembershipTable();
        
        // Should only contain self
        assertEquals(1, membership.size());
        assertTrue(membership.containsKey("node1"));
        assertEquals(MembershipState.UP, membership.get("node1").getState());
    }

    @Test
    void testInitializationWithSeeds() {
        HashRingNode seed1 = new HashRingNode("seed1", "localhost", 8081, 3, 1);
        HashRingNode seed2 = new HashRingNode("seed2", "localhost", 8082, 3, 1);
        
        List<HashRingNode> seedNodes = List.of(seed1, seed2);
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        Map<String, MembershipEntry> membership = gossipManager.getMembershipTable();
        
        // Should contain self + 2 seeds
        assertEquals(3, membership.size());
        assertTrue(membership.containsKey("node1"));
        assertTrue(membership.containsKey("seed1"));
        assertTrue(membership.containsKey("seed2"));
        
        assertEquals(MembershipState.UP, membership.get("seed1").getState());
        assertEquals(MembershipState.UP, membership.get("seed2").getState());
    }

    @Test
    void testSelfNotIncludedInSeeds() {
        // Self node is in seed list (should be ignored)
        List<HashRingNode> seedNodes = List.of(selfNode);
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        Map<String, MembershipEntry> membership = gossipManager.getMembershipTable();
        
        // Should only contain self once
        assertEquals(1, membership.size());
        assertTrue(membership.containsKey("node1"));
    }

    @Test
    void testHandleIncomingGossipNewNode() throws Exception {
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        // Create incoming gossip with a new node
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 3, 1);
        MembershipEntry entry2 = new MembershipEntry(node2, MembershipState.UP, 1);
        
        List<MembershipEntry> incomingMembers = List.of(entry2);
        GossipMessage incomingMsg = new GossipMessage(incomingMembers);
        
        GossipMessage response = gossipManager.handleIncomingGossip(incomingMsg, "node2");
        
        Map<String, MembershipEntry> membership = gossipManager.getMembershipTable();
        
        // Should now contain both nodes
        assertEquals(2, membership.size());
        assertTrue(membership.containsKey("node1"));
        assertTrue(membership.containsKey("node2"));
        assertEquals(MembershipState.UP, membership.get("node2").getState());
        
        // Response should contain our membership
        assertNotNull(response);
        assertEquals(2, response.getMembers().size());
    }

    @Test
    void testHandleIncomingGossipUpdateHeartbeat() throws Exception {
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        assertEquals(1, gossipManager.getMembershipTable().size());
        // Add node2 manually with heartbeat 1
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 3, 1);
        MembershipEntry entry2 = new MembershipEntry(node2, MembershipState.UP, 0);
        gossipManager.addToMembershipTable("node2", entry2);

        assertEquals(2, gossipManager.getMembershipTable().size());
        assertTrue(gossipManager.getMembershipTable().containsKey("node2"));

        // Receive gossip with higher heartbeat
        MembershipEntry updatedEntry = new MembershipEntry(node2, MembershipState.UP, 5);
        GossipMessage incomingMsg = new GossipMessage(List.of(updatedEntry));
        
        gossipManager.handleIncomingGossip(incomingMsg, "node2");
        
        Map<String, MembershipEntry> membership = gossipManager.getMembershipTable();
        assertEquals(5, membership.get("node2").getHeartbeat());
    }

    @Test
    void testHandleIncomingGossipIgnoreOlderHeartbeat() throws Exception {
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        // Add node2 with heartbeat 5
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 3, 1);
        MembershipEntry entry2 = new MembershipEntry(node2, MembershipState.UP, 5);
        gossipManager.addToMembershipTable("node2", entry2);
        
        // Receive gossip with lower heartbeat (should be ignored)
        MembershipEntry olderEntry = new MembershipEntry(node2, MembershipState.SUSPECT, 3);
        GossipMessage incomingMsg = new GossipMessage(List.of(olderEntry));
        
        gossipManager.handleIncomingGossip(incomingMsg, "node2");
        
        Map<String, MembershipEntry> membership = gossipManager.getMembershipTable();
        assertEquals(5, membership.get("node2").getHeartbeat());
        assertEquals(MembershipState.UP, membership.get("node2").getState());
    }

    @Test
    void testHandleIncomingGossipPromoteSuspectToUp() throws Exception {
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        MockZeroMQManager mockZmq = new MockZeroMQManager();
        gossipManager.setZmqManager(mockZmq);
        // Add node2 as SUSPECT
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 3, 1);
        MembershipEntry entry2 = new MembershipEntry(node2, MembershipState.SUSPECT, 5);
        gossipManager.addToMembershipTable("node2", entry2);
        
        // Receive gossip from node2 with itself as UP in the message
        // (node2 sends its own membership table which includes itself as UP)
        MembershipEntry node2SelfEntry = new MembershipEntry(node2, MembershipState.UP, 10);
        gossipManager.handleIncomingGossip(new GossipMessage(List.of(node2SelfEntry)), "node2");
        
        Map<String, MembershipEntry> membership = gossipManager.getMembershipTable();
        assertEquals(MembershipState.UP, membership.get("node2").getState());
    }

    @Test
    void testHandleIncomingGossipNotDemotingSelf() {
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        // Create gossip containing self node with different heartbeat and state
        MembershipEntry selfEntry = new MembershipEntry(selfNode, MembershipState.SUSPECT, 999);
        GossipMessage incomingMsg = new GossipMessage(List.of(selfEntry));
        
        gossipManager.handleIncomingGossip(incomingMsg, "node2");
        
        Map<String, MembershipEntry> membership = gossipManager.getMembershipTable();
        
        // Self should still be UP (not demoted to SUSPECT)
        // updateMembershipState increments heartbeat, so 999 + 1 = 1000
        assertEquals(MembershipState.UP, membership.get("node1").getState());
        assertEquals(1000, membership.get("node1").getHeartbeat());
    }

    @Test
    void testGetUpNodes() {
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        // Add various nodes in different states
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 3, 1);
        HashRingNode node3 = new HashRingNode("node3", "localhost", 8082, 3, 1);
        HashRingNode node4 = new HashRingNode("node4", "localhost", 8083, 3, 1);
        
        gossipManager.addToMembershipTable("node2", new MembershipEntry(node2, MembershipState.UP, 1));
        gossipManager.addToMembershipTable("node3", new MembershipEntry(node3, MembershipState.SUSPECT, 1));
        gossipManager.addToMembershipTable("node4", new MembershipEntry(node4, MembershipState.DOWN, 1));
        
        List<HashRingNode> upNodes = gossipManager.getUpNodes();
        
        // Should only contain UP nodes (node1 and node2)
        assertEquals(2, upNodes.size());
        assertTrue(upNodes.stream().anyMatch(n -> n.getNodeId().equals("node1")));
        assertTrue(upNodes.stream().anyMatch(n -> n.getNodeId().equals("node2")));
        assertFalse(upNodes.stream().anyMatch(n -> n.getNodeId().equals("node3")));
        assertFalse(upNodes.stream().anyMatch(n -> n.getNodeId().equals("node4")));
    }

    @Test
    void testPersistenceToDatabase() {
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        // Add a node
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 3, 1);
        MembershipEntry entry2 = new MembershipEntry(node2, MembershipState.UP, 1);
        GossipMessage incomingMsg = new GossipMessage(List.of(entry2));
        
        gossipManager.handleIncomingGossip(incomingMsg, "node2");
        
        // Check database
        String storedJson = db.getMembership("node2");
        assertNotNull(storedJson);
        
        MembershipEntry stored = MembershipEntry.fromJson(storedJson);
        assertEquals("node2", stored.getNode().getNodeId());
        assertEquals(MembershipState.UP, stored.getState());
    }
    @Test
    void testLoadingFromDatabaseMarksAsLoadedFromDB() {
        // Pre-populate database with membership entries
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 3, 1);
        MembershipEntry entry2 = new MembershipEntry(node2, MembershipState.UP, 5);
        db.putMembership("node2", entry2.toJson());
        
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        Map<String, MembershipEntry> membership = gossipManager.getMembershipTable();
        
        // node2 should be loaded as LOADED_FROM_DB (not UP or SUSPECT)
        assertTrue(membership.containsKey("node2"));
        assertEquals(MembershipState.LOADED_FROM_DB, membership.get("node2").getState());
    }

    @Test
    void testSeedNodesOverrideDatabaseEntries() {
        // Pre-populate database with node2 as SUSPECT
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 3, 1);
        MembershipEntry entry2 = new MembershipEntry(node2, MembershipState.SUSPECT, 5);
        db.putMembership("node2", entry2.toJson());
        
        // But include node2 in seed nodes
        List<HashRingNode> seedNodes = List.of(node2);
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        Map<String, MembershipEntry> membership = gossipManager.getMembershipTable();
        
        // node2 should be UP (seed nodes override DB)
        assertEquals(MembershipState.UP, membership.get("node2").getState());
    }

    @Test
    void testDownNodesIgnoredFromDatabase() {
        // Pre-populate database with DOWN node
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 3, 1);
        MembershipEntry entry2 = new MembershipEntry(node2, MembershipState.DOWN, 5);
        db.putMembership("node2", entry2.toJson());
        
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        Map<String, MembershipEntry> membership = gossipManager.getMembershipTable();
        
        // node2 should NOT be in membership table (DOWN nodes ignored)
        assertFalse(membership.containsKey("node2"));
        assertEquals(1, membership.size()); // Only self
    }

    @Test
    void testLeavingNodesIgnoredFromDatabase() {
        // Pre-populate database with LEAVING node
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 3, 1);
        MembershipEntry entry2 = new MembershipEntry(node2, MembershipState.LEAVING, 5);
        db.putMembership("node2", entry2.toJson());
        
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        Map<String, MembershipEntry> membership = gossipManager.getMembershipTable();
        
        // node2 should NOT be in membership table (LEAVING nodes ignored)
        assertFalse(membership.containsKey("node2"));
        assertEquals(1, membership.size()); // Only self
    }

    @Test
    void testUpdateMembershipState() {
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        // Add node2
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 3, 1);
        MembershipEntry entry2 = new MembershipEntry(node2, MembershipState.UP, 5);
        gossipManager.addToMembershipTable("node2", entry2);
        
        // Update state to SUSPECT
        gossipManager.updateMembershipState(entry2, MembershipState.SUSPECT);
        
        // Check it was updated
        assertEquals(MembershipState.SUSPECT, entry2.getState());
        assertEquals(6, entry2.getHeartbeat()); // Heartbeat should increment
        
        // Check it was persisted
        String stored = db.getMembership("node2");
        MembershipEntry storedEntry = MembershipEntry.fromJson(stored);
        assertEquals(MembershipState.SUSPECT, storedEntry.getState());
        assertEquals(6, storedEntry.getHeartbeat());
    }

    @Test
    void testPromotingDownToUp() {
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        // Add node2 as DOWN
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 3, 1);
        MembershipEntry entry2 = new MembershipEntry(node2, MembershipState.DOWN, 5);
        gossipManager.addToMembershipTable("node2", entry2);
        
        // Receive gossip from node2 with itself as UP (it's alive and sending gossip!)
        MembershipEntry node2SelfEntry = new MembershipEntry(node2, MembershipState.UP, 10);
        gossipManager.handleIncomingGossip(new GossipMessage(List.of(node2SelfEntry)), "node2");
        
        // Should be promoted to UP
        Map<String, MembershipEntry> membership = gossipManager.getMembershipTable();
        assertEquals(MembershipState.UP, membership.get("node2").getState());
    }

    @Test
    void testMergingMultipleNodesAtOnce() {
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        // Create gossip with multiple new nodes
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 3, 1);
        HashRingNode node3 = new HashRingNode("node3", "localhost", 8082, 3, 1);
        HashRingNode node4 = new HashRingNode("node4", "localhost", 8083, 3, 1);
        
        List<MembershipEntry> entries = List.of(
            new MembershipEntry(node2, MembershipState.UP, 1),
            new MembershipEntry(node3, MembershipState.UP, 1),
            new MembershipEntry(node4, MembershipState.UP, 1)
        );
        
        GossipMessage msg = new GossipMessage(entries);
        gossipManager.handleIncomingGossip(msg, "node2");
        
        Map<String, MembershipEntry> membership = gossipManager.getMembershipTable();
        
        // All nodes should be added
        assertEquals(4, membership.size()); // self + 3 new nodes
        assertTrue(membership.containsKey("node2"));
        assertTrue(membership.containsKey("node3"));
        assertTrue(membership.containsKey("node4"));
    }

    @Test
    void testApplicationKeysAreNotAffectedByMembershipKeys() {
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        // Add application keys
        db.put("shopping_list_1", "{\"items\":[]}");
        db.put("shopping_list_2", "{\"items\":[]}");
        
        // Membership operations shouldn't affect application keys
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 3, 1);
        MembershipEntry entry2 = new MembershipEntry(node2, MembershipState.UP, 1);
        
        GossipMessage msg = new GossipMessage(List.of(entry2));
        gossipManager.handleIncomingGossip(msg, "node2");
        
        // Application keys should still exist
        assertNotNull(db.get("shopping_list_1"));
        assertNotNull(db.get("shopping_list_2"));
        
        // And should be in the application keys list
        List<String> appKeys = db.listApplicationKeys();
        assertEquals(2, appKeys.size());
        assertTrue(appKeys.contains("shopping_list_1"));
        assertTrue(appKeys.contains("shopping_list_2"));
    }

    @Test
    void testMembershipPersistence() {
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        // Add node2
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 3, 1);
        MembershipEntry entry2 = new MembershipEntry(node2, MembershipState.UP, 1);
        
        gossipManager.handleIncomingGossip(new GossipMessage(List.of(entry2)), "node2");
        
        // Check it was persisted
        String storedJson = db.getMembership("node2");
        assertNotNull(storedJson);
        
        MembershipEntry stored = MembershipEntry.fromJson(storedJson);
        assertEquals("node2", stored.getNode().getNodeId());
        assertEquals(MembershipState.UP, stored.getState());
    }

    @Test
    void testSelfNodeAlwaysUp() {
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        Map<String, MembershipEntry> membership = gossipManager.getMembershipTable();
        
        // Self should always be UP
        assertTrue(membership.containsKey("node1"));
        assertEquals(MembershipState.UP, membership.get("node1").getState());
        
        // Try to add self as SUSPECT through gossip (should be ignored)
        MembershipEntry suspectSelf = new MembershipEntry(selfNode, MembershipState.SUSPECT, 999);
        gossipManager.handleIncomingGossip(new GossipMessage(List.of(suspectSelf)), "node2");
        
        // Self should still be UP
        assertEquals(MembershipState.UP, membership.get("node1").getState());
    }

    @Test
    void testFailureBasedStateTransitions() {
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);

        // Add node2 as UP
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 3, 1);
        MembershipEntry entry2 = new MembershipEntry(node2, MembershipState.UP, 0);
        gossipManager.addToMembershipTable("node2", entry2);

        // First failure should move UP -> SUSPECT (threshold = 1)
        gossipManager.markNodeUnresponsive("node2");
        Map<String, MembershipEntry> membership1 = gossipManager.getMembershipTable();
        assertEquals(MembershipState.SUSPECT, membership1.get("node2").getState());
        assertEquals(1, membership1.get("node2").getFailureCount());

        // SUSPECT nodes require 300 failures to go DOWN
        for (int i = 0; i < 300; i++) {
            gossipManager.markNodeUnresponsive("node2");
        }
        Map<String, MembershipEntry> membership2 = gossipManager.getMembershipTable();
        assertEquals(MembershipState.DOWN, membership2.get("node2").getState());
        assertTrue(membership2.get("node2").getFailureCount() >= 3);
    }

    @Test
    void testMarkNodeResponsiveResetsFailureAndPromotes() throws Exception {
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        // Set a mock ZMQ manager to avoid NPE
        MockZeroMQManager mockZmq = new MockZeroMQManager();
        gossipManager.setZmqManager(mockZmq);

        // Add node2 as SUSPECT with failures
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 3, 1);
        MembershipEntry entry2 = new MembershipEntry(node2, MembershipState.SUSPECT, 0);
        gossipManager.addToMembershipTable("node2", entry2);

        // Simulate some failures
        gossipManager.markNodeUnresponsive("node2");
        gossipManager.markNodeUnresponsive("node2");
        Map<String, MembershipEntry> before = gossipManager.getMembershipTable();
        assertEquals(MembershipState.SUSPECT, before.get("node2").getState());
        assertTrue(before.get("node2").getFailureCount() >= 2);

        // Now simulate node responding
        gossipManager.markNodeResponsive("node2");
        Map<String, MembershipEntry> after = gossipManager.getMembershipTable();
        assertEquals(MembershipState.UP, after.get("node2").getState());
        assertEquals(0, after.get("node2").getFailureCount());
    }

    @Test
    void testMarkUnresponsiveIgnoredForSelf() {
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);

        // Try marking self unresponsive - should be ignored
        gossipManager.markNodeUnresponsive("node1");
        Map<String, MembershipEntry> membership = gossipManager.getMembershipTable();
        assertEquals(MembershipState.UP, membership.get("node1").getState());
        assertEquals(0, membership.get("node1").getFailureCount());
    }
    
    /**
     * Mock ZeroMQManager for testing without actual network communication
     */
    private static class MockZeroMQManager extends sdle.shopping_list.network.ZeroMQManager {
        public MockZeroMQManager() {
            super(null, null, null, null);
        }
        
        @Override
        public void restoreHintedHandoff(String targetNodeId) {
            // Do nothing - just a mock
        }
        @Override
        public void sendShutdownGossip() {
            // Do nothing
        }
    }

}
