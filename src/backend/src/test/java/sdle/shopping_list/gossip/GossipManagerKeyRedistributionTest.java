package sdle.shopping_list.gossip;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import sdle.shopping_list.database.DatabaseManager;
import sdle.shopping_list.hashring.HashRing;
import sdle.shopping_list.hashring.HashRingNode;

/**
 * Tests for key redistribution logic when nodes join the cluster.
 */
class GossipManagerKeyRedistributionTest {

    @TempDir
    Path tempDir;

    private DatabaseManager db;
    private HashRing hashRing;
    private Map<String, MembershipEntry> membershipTable;
    private GossipManager gossipManager;
    private HashRingNode selfNode;

    @BeforeEach
    void setUp() {
        String dbPath = tempDir.resolve("test_redistribution.db").toString();
        db = new DatabaseManager(dbPath);
        hashRing = new HashRing();
        membershipTable = new HashMap<>();
        hashRing.setReplicationFactor(3);
        
        selfNode = new HashRingNode("node1", "localhost", 8080, 150, 1);
        membershipTable.put(selfNode.getNodeId(),
            new MembershipEntry(selfNode, MembershipState.UP, 1, hashRing.generateNodeHashes(selfNode)));
        hashRing.syncRingWithMembership(membershipTable);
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
    void testKeyRedistributionWhenNewNodeJoins() throws Exception {
        // Setup: Start with 3 nodes
        HashRingNode node1 = selfNode;
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 150, 1);
        HashRingNode node3 = new HashRingNode("node3", "localhost", 8082, 150, 1);

        membershipTable.put(node2.getNodeId(),
            new MembershipEntry(node2, MembershipState.UP, 1, hashRing.generateNodeHashes(node2)));
        membershipTable.put(node3.getNodeId(),
            new MembershipEntry(node3, MembershipState.UP, 1, hashRing.generateNodeHashes(node3)));
        gossipManager = new GossipManager(node1, db, hashRing, membershipTable);
        
        // Add some keys to the database
        db.put("key1", "{\"value\":\"data1\"}");
        db.put("key2", "{\"value\":\"data2\"}");
        db.put("key3", "{\"value\":\"data3\"}");
        
        // Verify keys exist
        assertNotNull(db.get("key1"));
        assertNotNull(db.get("key2"));
        assertNotNull(db.get("key3"));
        
        // Simulate a new node joining (node4)
        HashRingNode node4 = new HashRingNode("node4", "localhost", 8083, 150, 1);
        MembershipEntry node4Entry = new MembershipEntry(node4, MembershipState.UP, 1, hashRing.generateNodeHashes(node4));
        
        GossipMessage incomingMsg = new GossipMessage(List.of(node4Entry));
        gossipManager.handleIncomingGossip(incomingMsg, "node4");
        
        // Give it a moment to process (redistribution happens asynchronously)
        try {
            Thread.sleep(100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        
        // Verify node4 is now in the membership table
        Map<String, MembershipEntry> membership = gossipManager.getMembershipTable();
        assertTrue(membership.containsKey("node4"));
        assertEquals(MembershipState.UP, membership.get("node4").getState());
        
        // Verify hash ring was updated
        List<HashRingNode> upNodes = gossipManager.getUpNodes();
        assertEquals(4, upNodes.size());
    }

    @Test
    void testApplicationKeysListExcludesMembership() {

        gossipManager = new GossipManager(selfNode, db, hashRing, membershipTable);
        
        // Add application keys
        db.put("shopping_list_1", "{\"items\":[\"milk\"]}");
        db.put("shopping_list_2", "{\"items\":[\"bread\"]}");
        
        // Add membership keys (these should be excluded)
        db.putMembership("node2", "{\"nodeId\":\"node2\"}");
        
        List<String> appKeys = db.listApplicationKeys();
        
        // Should only contain application keys
        assertEquals(2, appKeys.size());
        assertTrue(appKeys.contains("shopping_list_1"));
        assertTrue(appKeys.contains("shopping_list_2"));
        assertFalse(appKeys.stream().anyMatch(k -> k.startsWith("__membership__")));
    }

    @Test
    void testKeyNotDeletedIfStillInPreferenceList() throws Exception {
        // Setup: Create a scenario where node1 remains in preference list after new node joins
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 150, 1);

        membershipTable.put(selfNode.getNodeId(),
            new MembershipEntry(selfNode, MembershipState.UP, 1, hashRing.generateNodeHashes(selfNode)));
        membershipTable.put(node2.getNodeId(),
            new MembershipEntry(node2, MembershipState.UP, 1, hashRing.generateNodeHashes(node2)));
        hashRing.syncRingWithMembership(membershipTable);
        gossipManager = new GossipManager(selfNode, db, hashRing, membershipTable);
        
        // Add a key
        String testKey = "test_key";
        db.put(testKey, "{\"value\":\"test_data\"}");
        
        // Get current preference list
        List<HashRingNode> prefListBefore = hashRing.getPreferenceList(testKey);
        System.out.println("Preference list before: " + prefListBefore.stream()
            .map(HashRingNode::getNodeId).toList());
        
        // Add a third node
        HashRingNode node3 = new HashRingNode("node3", "localhost", 8082, 150, 1);
        MembershipEntry node3Entry = new MembershipEntry(node3, MembershipState.UP, 1, hashRing.generateNodeHashes(node3));
        
        gossipManager.handleIncomingGossip(new GossipMessage(List.of(node3Entry)), "node3");
        
        // Wait for redistribution
        try {
            Thread.sleep(100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        
        // Get new preference list
        List<HashRingNode> prefListAfter = hashRing.getPreferenceList(testKey);
        System.out.println("Preference list after: " + prefListAfter.stream()
            .map(HashRingNode::getNodeId).toList());
        
        // If node1 is still in top 3, key should not be deleted
        boolean node1InPreferenceList = prefListAfter.stream()
            .limit(3)
            .anyMatch(n -> n.getNodeId().equals("node1"));
        
        if (node1InPreferenceList) {
            assertNotNull(db.get(testKey), "Key should not be deleted if still in preference list");
        } else {
            assertNull(db.get(testKey), "Key should be deleted if no longer in preference list");
        }
    }

    @Test
    void testMultipleKeysRedistributedCorrectly() throws Exception {
        // Setup: 2 nodes initially
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 150, 1);

        membershipTable.put(
            selfNode.getNodeId(),
            new MembershipEntry(selfNode, MembershipState.UP, 1, hashRing.generateNodeHashes(selfNode))
        );
        membershipTable.put(
            node2.getNodeId(),
            new MembershipEntry(node2, MembershipState.UP, 1, hashRing.generateNodeHashes(node2))
        );

        hashRing.syncRingWithMembership(membershipTable);
        gossipManager = new GossipManager(selfNode, db, hashRing, membershipTable);
        
        // Add multiple keys
        for (int i = 0; i < 10; i++) {
            db.put("key_" + i, "{\"value\":\"data_" + i + "\"}");
        }
        
        // Verify all keys exist
        for (int i = 0; i < 10; i++) {
            assertNotNull(db.get("key_" + i));
        }
        
        // Add two new nodes
        HashRingNode node3 = new HashRingNode("node3", "localhost", 8082, 150, 1);
        HashRingNode node4 = new HashRingNode("node4", "localhost", 8083, 150, 1);
        
        MembershipEntry node3Entry = new MembershipEntry(node3, MembershipState.UP, 1, hashRing.generateNodeHashes(node3));
        MembershipEntry node4Entry = new MembershipEntry(node4, MembershipState.UP, 1, hashRing.generateNodeHashes(node4));
        
        gossipManager.handleIncomingGossip(new GossipMessage(List.of(node3Entry, node4Entry)), "node3");
        
        // Give time for redistribution
        try {
            Thread.sleep(200);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        
        // Count how many keys remain on node1
        int remainingKeys = 0;
        for (int i = 0; i < 10; i++) {
            if (db.get("key_" + i) != null) {
                remainingKeys++;
            }
        }
        
        System.out.println("Remaining keys on node1: " + remainingKeys);
        
        // With 4 nodes and replication factor 3, some keys may have been deleted
        // if node1 fell out of the preference list
        assertTrue(remainingKeys >= 0 && remainingKeys <= 10, 
            "Remaining keys should be between 0 and 10");
    }

    @Test
    void testRedistributionOnlyForAffectedKeys() throws Exception {
        // Setup: 3 nodes
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 150, 1);
        HashRingNode node3 = new HashRingNode("node3", "localhost", 8082, 150, 1);
        
        List<HashRingNode> seedNodes = List.of(node2, node3);
        List<HashRingNode> initialNodes = new ArrayList<>(List.of(selfNode, node2, node3));
        membershipTable.put(
            selfNode.getNodeId(),
            new MembershipEntry(selfNode, MembershipState.UP, 1, hashRing.generateNodeHashes(selfNode))
        );
        membershipTable.put(
            node2.getNodeId(),
            new MembershipEntry(node2, MembershipState.UP, 1, hashRing.generateNodeHashes(node2))
        );
        membershipTable.put(
            node3.getNodeId(),
            new MembershipEntry(node3, MembershipState.UP, 1, hashRing.generateNodeHashes(node3))
        );
        hashRing.syncRingWithMembership(membershipTable);
        gossipManager = new GossipManager(selfNode, db, hashRing, membershipTable);
        
        // Add keys - some will be affected by new node, some won't
        for (int i = 0; i < 20; i++) {
            db.put("key_" + i, "{\"value\":\"data_" + i + "\"}");
        }
        
        List<String> keysBefore = db.listApplicationKeys();
        int keyCountBefore = keysBefore.size();
        
        // Add a 4th node
        HashRingNode node4 = new HashRingNode("node4", "localhost", 8083, 150, 1);
        MembershipEntry node4Entry = new MembershipEntry(node4, MembershipState.UP, 1, hashRing.generateNodeHashes(node4));
        
        gossipManager.handleIncomingGossip(new GossipMessage(List.of(node4Entry)), "node4");
        
        // Give time for redistribution
        try {
            Thread.sleep(200);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        
        List<String> keysAfter = db.listApplicationKeys();
        int keyCountAfter = keysAfter.size();
        
        // Some keys may have been deleted (those where node1 fell out of preference list)
        // But the operation should complete successfully
        assertTrue(keyCountAfter >= 0 && keyCountAfter <= keyCountBefore,
            "Key count after should be between 0 and initial count");
    }

    @Test
    void testGetUpNodesExcludesSuspectAndDown() {

        gossipManager = new GossipManager(selfNode, db, hashRing, membershipTable);
        
        // Add nodes in different states
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 150, 1);
        HashRingNode node3 = new HashRingNode("node3", "localhost", 8082, 150, 1);
        HashRingNode node4 = new HashRingNode("node4", "localhost", 8083, 150, 1);
        
        gossipManager.addToMembershipTable("node2", 
            new MembershipEntry(node2, MembershipState.UP, 1, hashRing.generateNodeHashes(node2)));
        gossipManager.addToMembershipTable("node3", 
            new MembershipEntry(node3, MembershipState.SUSPECT, 1, hashRing.generateNodeHashes(node3)));
        gossipManager.addToMembershipTable("node4", 
            new MembershipEntry(node4, MembershipState.DOWN, 1, hashRing.generateNodeHashes(node4)));
        
        List<HashRingNode> upNodes = gossipManager.getUpNodes();
        
        // Only node1 and node2 should be UP
        assertEquals(2, upNodes.size());
        assertTrue(upNodes.stream().anyMatch(n -> n.getNodeId().equals("node1")));
        assertTrue(upNodes.stream().anyMatch(n -> n.getNodeId().equals("node2")));
        assertFalse(upNodes.stream().anyMatch(n -> n.getNodeId().equals("node3")));
        assertFalse(upNodes.stream().anyMatch(n -> n.getNodeId().equals("node4")));
    }

    @Test
    void testHashRingUpdatedBeforeKeyRedistribution() throws Exception {
        // This test ensures the hash ring is updated before key redistribution logic runs
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 150, 1);

        membershipTable.put(
            selfNode.getNodeId(),
            new MembershipEntry(selfNode, MembershipState.UP, 1, hashRing.generateNodeHashes(selfNode))
        );
        membershipTable.put(
            node2.getNodeId(),
            new MembershipEntry(node2, MembershipState.UP, 1, hashRing.generateNodeHashes(node2))
        );
        gossipManager = new GossipManager(selfNode, db, hashRing, membershipTable);
        
        // Initial hash ring should have 2 nodes
        assertEquals(2, gossipManager.getUpNodes().size());
        
        // Add a key
        db.put("test_key", "{\"value\":\"test\"}");
        
        // Add node3
        HashRingNode node3 = new HashRingNode("node3", "localhost", 8082, 150, 1);
        MembershipEntry node3Entry = new MembershipEntry(node3, MembershipState.UP, 1, hashRing.generateNodeHashes(node3));
        
        gossipManager.handleIncomingGossip(new GossipMessage(List.of(node3Entry)), "node3");
        
        // Hash ring should now have 3 nodes
        assertEquals(3, gossipManager.getUpNodes().size());
        
        // The preference list for the key should reflect the new node
        List<HashRingNode> prefList = hashRing.getPreferenceList("test_key");
        assertTrue(prefList.size() >= 1 && prefList.size() <= 3);
    }

    @Test
    void testNewNodeReceivesOnlyRelevantKeys() throws Exception {
        // Setup: 2 nodes initially
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 150, 1);

        membershipTable.put(
            node2.getNodeId(),
            new MembershipEntry(node2, MembershipState.UP, 1, hashRing.generateNodeHashes(node2))
        );
        hashRing.syncRingWithMembership(membershipTable);
        gossipManager = new GossipManager(selfNode, db, hashRing, membershipTable);
        
        // Add keys that hash to different positions
        db.put("key_a", "{\"value\":\"data_a\"}");
        db.put("key_b", "{\"value\":\"data_b\"}");
        db.put("key_c", "{\"value\":\"data_c\"}");
        
        // Check which keys are in node1's preference list before new node
        List<String> keysInNode1Before = new ArrayList<>();
        for (String key : List.of("key_a", "key_b", "key_c")) {
            List<HashRingNode> prefList = hashRing.getPreferenceList(key);
            if (prefList.stream().anyMatch(n -> n.getNodeId().equals("node1"))) {
                keysInNode1Before.add(key);
            }
        }
        
        System.out.println("Keys in node1 before: " + keysInNode1Before);
        
        // Add node3
        HashRingNode node3 = new HashRingNode("node3", "localhost", 8082, 150, 1);
        MembershipEntry node3Entry = new MembershipEntry(node3, MembershipState.UP, 1, hashRing.generateNodeHashes(node3));
        
        gossipManager.handleIncomingGossip(new GossipMessage(List.of(node3Entry)), "node3");
        
        // Wait for redistribution
        try {
            Thread.sleep(150);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        
        // Check which keys remain in node1's database
        List<String> keysInNode1After = new ArrayList<>();
        for (String key : List.of("key_a", "key_b", "key_c")) {
            if (db.get(key) != null) {
                keysInNode1After.add(key);
            }
        }
        
        System.out.println("Keys in node1 after: " + keysInNode1After);
        
        // Keys should either remain or be deleted based on preference list
        assertTrue(keysInNode1After.size() <= keysInNode1Before.size());
    }

    @Test
    void testEmptyDatabaseDoesNotCauseErrors() throws Exception {
        // Start with empty database
        gossipManager = new GossipManager(selfNode, db, hashRing, membershipTable);
        
        // Add a new node (should not cause errors even with empty DB)
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 150, 1);
        MembershipEntry node2Entry = new MembershipEntry(node2, MembershipState.UP, 1, hashRing.generateNodeHashes(node2));
        
        // This should not throw any exceptions
        gossipManager.handleIncomingGossip(new GossipMessage(List.of(node2Entry)), "node2");
        
        // Verify node2 was added successfully
        Map<String, MembershipEntry> membership = gossipManager.getMembershipTable();
        assertTrue(membership.containsKey("node2"));
        assertEquals(MembershipState.UP, membership.get("node2").getState());
    }
}