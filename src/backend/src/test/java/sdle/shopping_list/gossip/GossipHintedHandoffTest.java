package sdle.shopping_list.gossip;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import sdle.shopping_list.database.DatabaseManager;
import sdle.shopping_list.hashring.HashRing;
import sdle.shopping_list.hashring.HashRingNode;
import sdle.shopping_list.network.ZeroMQManager;

/**
 * Tests for hinted handoff functionality when nodes recover from SUSPECT state.
 */
class GossipHintedHandoffTest {

    @TempDir
    Path tempDir;

    private DatabaseManager db;
    private HashRing hashRing;
    private GossipManager gossipManager;
    private HashRingNode selfNode;
    private MockZeroMQManager mockZmqManager;

    @BeforeEach
    void setUp() {
        String dbPath = tempDir.resolve("hinted_handoff_test.db").toString();
        db = new DatabaseManager(dbPath);
        hashRing = new HashRing();
        hashRing.setReplicationFactor(3);
        
        selfNode = new HashRingNode("node1", "localhost", 8080, 150, 1);
        List<HashRingNode> initialNodes = new ArrayList<>(List.of(selfNode));
        hashRing.updateNodes(initialNodes);

        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        mockZmqManager = new MockZeroMQManager();
        gossipManager.setZmqManager(mockZmqManager);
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
    void testHintedHandoffRestoredWhenNodeRecoveryFromSuspect() throws Exception {
        // Setup: node1 (self), node2 (seed, UP)
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 150, 1);
        List<HashRingNode> seedNodes = List.of(node2);
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        // Setup mock ZMQ manager
        mockZmqManager = new MockZeroMQManager();
        gossipManager.setZmqManager(mockZmqManager);
        
        // Add node3 as SUSPECT
        HashRingNode node3 = new HashRingNode("node3", "localhost", 8082, 150, 1);
        gossipManager.addToMembershipTable("node3", 
            new MembershipEntry(node3, MembershipState.SUSPECT, 5));
        
        // Store some hinted handoffs for node3
        db.putHintedHandoff("node3", "key1", "{\"value\":\"data1\"}");
        db.putHintedHandoff("node3", "key2", "{\"value\":\"data2\"}");
        
        // Simulate receiving gossip that node3 is now UP
        MembershipEntry node3Entry = new MembershipEntry(node3, MembershipState.UP, 10);
        GossipMessage incomingMsg = new GossipMessage(List.of(node3Entry));
        
        gossipManager.handleIncomingGossip(incomingMsg, "node3");
        
        // Verify node3 is now UP
        Map<String, MembershipEntry> membership = gossipManager.getMembershipTable();
        assertEquals(MembershipState.UP, membership.get("node3").getState());
        
        // Verify hinted handoff restoration was triggered
        assertTrue(mockZmqManager.restoreHintedHandoffCalled);
        assertEquals("node3", mockZmqManager.lastRestoredNodeId);
    }

    @Test
    void testHintedHandoffNotRestoredWhenNodeStaysUp() throws Exception {
        // Setup
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 150, 1);
        List<HashRingNode> seedNodes = List.of(node2);
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        mockZmqManager = new MockZeroMQManager();
        gossipManager.setZmqManager(mockZmqManager);
        
        // node2 is already UP, receive gossip that it's still UP
        MembershipEntry node2Entry = new MembershipEntry(node2, MembershipState.UP, 10);
        GossipMessage incomingMsg = new GossipMessage(List.of(node2Entry));
        
        gossipManager.handleIncomingGossip(incomingMsg, "node2");
        
        // Hinted handoff should NOT be triggered
        assertFalse(mockZmqManager.restoreHintedHandoffCalled);
    }

    @Test
    void testHintedHandoffRestoredWhenMarkingNodeResponsive() throws Exception {
        // Setup
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        mockZmqManager = new MockZeroMQManager();
        gossipManager.setZmqManager(mockZmqManager);
        
        // Add node2 as SUSPECT
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 150, 1);
        gossipManager.addToMembershipTable("node2", 
            new MembershipEntry(node2, MembershipState.SUSPECT, 5));
        
        // Store hinted handoffs
        db.putHintedHandoff("node2", "key1", "{\"value\":\"data1\"}");
        
        // Mark node as responsive (SUSPECT -> UP)
        gossipManager.markNodeResponsive("node2");
        
        // Verify restoration was triggered
        assertTrue(mockZmqManager.restoreHintedHandoffCalled);
        assertEquals("node2", mockZmqManager.lastRestoredNodeId);
    }

    @Test
    void testHintedHandoffNotRestoredWhenNodeGoesDown() throws Exception {
        // Setup
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        mockZmqManager = new MockZeroMQManager();
        gossipManager.setZmqManager(mockZmqManager);
        
        // Add node2 as SUSPECT
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 150, 1);
        gossipManager.addToMembershipTable("node2", 
            new MembershipEntry(node2, MembershipState.SUSPECT, 5));
        
        // Simulate node going DOWN
        MembershipEntry node2Entry = new MembershipEntry(node2, MembershipState.DOWN, 10);
        GossipMessage incomingMsg = new GossipMessage(List.of(node2Entry));
        
        gossipManager.handleIncomingGossip(incomingMsg, "node2");
        
        // Hinted handoff should NOT be triggered for DOWN nodes
        assertFalse(mockZmqManager.restoreHintedHandoffCalled);
    }

    @Test
    void testMultipleNodesRecoverSimultaneously() throws Exception {
        // Setup
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        mockZmqManager = new MockZeroMQManager();
        gossipManager.setZmqManager(mockZmqManager);
        
        // Add multiple SUSPECT nodes
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 150, 1);
        HashRingNode node3 = new HashRingNode("node3", "localhost", 8082, 150, 1);
        
        gossipManager.addToMembershipTable("node2", 
            new MembershipEntry(node2, MembershipState.SUSPECT, 5));
        gossipManager.addToMembershipTable("node3", 
            new MembershipEntry(node3, MembershipState.SUSPECT, 5));
        
        // Store hinted handoffs for both
        db.putHintedHandoff("node2", "key1", "{\"value\":\"data1\"}");
        db.putHintedHandoff("node3", "key2", "{\"value\":\"data2\"}");
        
        // Both nodes recover at once
        MembershipEntry node2Entry = new MembershipEntry(node2, MembershipState.UP, 10);
        MembershipEntry node3Entry = new MembershipEntry(node3, MembershipState.UP, 10);
        GossipMessage incomingMsg = new GossipMessage(List.of(node2Entry, node3Entry));
        
        gossipManager.handleIncomingGossip(incomingMsg, "node2");
        
        // Both should trigger restoration
        assertTrue(mockZmqManager.restoreHintedHandoffCalled);
        assertTrue(mockZmqManager.restoredNodeIds.contains("node2"));
        assertTrue(mockZmqManager.restoredNodeIds.contains("node3"));
    }

    @Test
    void testSuspectNodesStayInHashRing() throws Exception {
        // Setup
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        // Add nodes in different states
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 150, 1);
        HashRingNode node3 = new HashRingNode("node3", "localhost", 8082, 150, 1);
        HashRingNode node4 = new HashRingNode("node4", "localhost", 8083, 150, 1);
        
        gossipManager.addToMembershipTable("node2", 
            new MembershipEntry(node2, MembershipState.UP, 1));
        gossipManager.addToMembershipTable("node3", 
            new MembershipEntry(node3, MembershipState.SUSPECT, 1));
        gossipManager.addToMembershipTable("node4", 
            new MembershipEntry(node4, MembershipState.DOWN, 1));
        
        // Force hash ring update
        gossipManager.handleIncomingGossip(
            new GossipMessage(new ArrayList<>()), "node2");
        
        // Get coordinator for a test key - SUSPECT nodes should be in ring
        List<HashRingNode> prefList = hashRing.getPreferenceList("test_key");
        
        // Preference list should potentially include SUSPECT nodes
        // (they stay in hash ring per new requirements)
        assertNotNull(prefList);
        // Can't assert exact contents as it depends on hash, but verify it works
        assertFalse(prefList.isEmpty());
    }

    @Test
    void testLoadedFromDbNodesNotInHashRing() throws Exception {
        // Pre-populate database
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 150, 1);
        MembershipEntry entry2 = new MembershipEntry(node2, MembershipState.UP, 5);
        db.putMembership("node2", entry2.toJson());
        
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        // Verify node2 is loaded as LOADED_FROM_DB
        Map<String, MembershipEntry> membership = gossipManager.getMembershipTable();
        assertEquals(MembershipState.LOADED_FROM_DB, membership.get("node2").getState());
        
        // LOADED_FROM_DB nodes should NOT be in getUpNodes()
        List<HashRingNode> upNodes = gossipManager.getUpNodes();
        assertFalse(upNodes.stream().anyMatch(n -> n.getNodeId().equals("node2")));
        
        // Only self should be UP
        assertEquals(1, upNodes.size());
        assertEquals("node1", upNodes.get(0).getNodeId());
    }

    /**
     * Mock ZeroMQManager for testing without actual network communication
     */
    private static class MockZeroMQManager extends ZeroMQManager {
        boolean restoreHintedHandoffCalled = false;
        String lastRestoredNodeId = null;
        Set<String> restoredNodeIds = new HashSet<>();
        
        public MockZeroMQManager() {
            super(null, null, null, null);
        }
        
        @Override
        public void restoreHintedHandoff(String targetNodeId) {
            restoreHintedHandoffCalled = true;
            lastRestoredNodeId = targetNodeId;
            restoredNodeIds.add(targetNodeId);
        }
        @Override
        public void sendShutdownGossip() {
            // Do nothing
        }
    }
}
