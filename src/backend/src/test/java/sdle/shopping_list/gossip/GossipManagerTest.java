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
    void testHandleIncomingGossipNewNode() {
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
    void testHandleIncomingGossipUpdateHeartbeat() {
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
    void testHandleIncomingGossipIgnoreOlderHeartbeat() {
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
    void testHandleIncomingGossipPromoteSuspectToUp() {
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        // Add node2 as SUSPECT
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 3, 1);
        MembershipEntry entry2 = new MembershipEntry(node2, MembershipState.SUSPECT, 5);
        gossipManager.addToMembershipTable("node2", entry2);
        
        // Receive gossip from node2 (means it's alive)
        gossipManager.handleIncomingGossip(new GossipMessage(new ArrayList<>()), "node2");
        
        Map<String, MembershipEntry> membership = gossipManager.getMembershipTable();
        assertEquals(MembershipState.UP, membership.get("node2").getState());
    }

    @Test
    void testHandleIncomingGossipIgnoreSelf() {
        List<HashRingNode> seedNodes = new ArrayList<>();
        gossipManager = new GossipManager(selfNode, db, hashRing, seedNodes);
        
        // Create gossip containing self node with different heartbeat
        MembershipEntry selfEntry = new MembershipEntry(selfNode, MembershipState.SUSPECT, 999);
        GossipMessage incomingMsg = new GossipMessage(List.of(selfEntry));
        
        gossipManager.handleIncomingGossip(incomingMsg, "node2");
        
        Map<String, MembershipEntry> membership = gossipManager.getMembershipTable();
        
        // Self should still be UP with heartbeat 0
        assertEquals(MembershipState.UP, membership.get("node1").getState());
        assertEquals(0, membership.get("node1").getHeartbeat());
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
}
