package sdle.shopping_list.gossip;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import sdle.shopping_list.database.DatabaseManager;
import sdle.shopping_list.hashring.HashRing;
import sdle.shopping_list.hashring.HashRingNode;

class GossipFailureDetectionTest {

    @TempDir
    Path tempDir;

    private DatabaseManager db;
    private HashRing hashRing;
    private Map<String, MembershipEntry> membershipTable;
    private GossipManager gossipManager;
    private HashRingNode selfNode;

    @BeforeEach
    void setup() {
        String dbPath = tempDir.resolve("failure_test.db").toString();
        db = new DatabaseManager(dbPath);
        hashRing = new HashRing();
        selfNode = new HashRingNode("node1", "localhost", 8080, 3, 1);
    }

    @AfterEach
    void teardown() {
        if (gossipManager != null) gossipManager.shutdown();
        if (db != null) db.close();
    }

    @Test
    void failureCountsAndTransitions() {
        gossipManager = new GossipManager(selfNode, db, hashRing, new ConcurrentHashMap<>());

        HashRingNode nodeA = new HashRingNode("nodeA", "localhost", 8081, 3, 1);
        gossipManager.addToMembershipTable("nodeA", new MembershipEntry(nodeA, MembershipState.UP, 0, new ArrayList<>()));

        // simulate 1 failure -> SUSPECT
        gossipManager.markNodeUnresponsive("nodeA");
        Map<String, MembershipEntry> m1 = gossipManager.getMembershipTable();
        assertEquals(MembershipState.SUSPECT, m1.get("nodeA").getState());
        assertEquals(1, m1.get("nodeA").getFailureCount());
        for (int i = 0; i < 300; i++) {
            gossipManager.markNodeUnresponsive("nodeA");
        }

        // SUSPECT requires 300 failures to go DOWN
        Map<String, MembershipEntry> m2 = gossipManager.getMembershipTable();
        assertEquals(MembershipState.DOWN, m2.get("nodeA").getState());
        assertTrue(m2.get("nodeA").getFailureCount() >= 3);
    }

    @Test
    void suspectRespondsThenRecovers() throws Exception {
        gossipManager = new GossipManager(selfNode, db, hashRing, new ConcurrentHashMap<>());
        // Set a mock ZMQ manager to avoid NPE
        MockZeroMQManager mockZmq = new MockZeroMQManager();
        gossipManager.setZmqManager(mockZmq);

        HashRingNode nodeB = new HashRingNode("nodeB", "localhost", 8082, 3, 1);
        gossipManager.addToMembershipTable("nodeB", new MembershipEntry(nodeB, MembershipState.SUSPECT, 0, new ArrayList<>()));

        // ensure it has failure counts
        gossipManager.markNodeUnresponsive("nodeB");
        Map<String, MembershipEntry> before = gossipManager.getMembershipTable();
        assertTrue(before.get("nodeB").getFailureCount() >= 1);
        assertEquals(MembershipState.SUSPECT, before.get("nodeB").getState());

        // now simulate a response
        gossipManager.markNodeResponsive("nodeB");
        Map<String, MembershipEntry> after = gossipManager.getMembershipTable();
        assertEquals(MembershipState.UP, after.get("nodeB").getState());
        assertEquals(0, after.get("nodeB").getFailureCount());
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
