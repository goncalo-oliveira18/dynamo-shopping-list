package sdle.shopping_list.gossip;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.*;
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
        gossipManager = new GossipManager(selfNode, db, hashRing, new ArrayList<>());

        HashRingNode nodeA = new HashRingNode("nodeA", "localhost", 8081, 3, 1);
        gossipManager.addToMembershipTable("nodeA", new MembershipEntry(nodeA, MembershipState.UP, 0));

        // simulate 1 failure -> SUSPECT
        gossipManager.markNodeUnresponsive("nodeA");
        Map<String, MembershipEntry> m1 = gossipManager.getMembershipTable();
        assertEquals(MembershipState.SUSPECT, m1.get("nodeA").getState());
        assertEquals(1, m1.get("nodeA").getFailureCount());

        // simulate 2 more failures -> DOWN
        gossipManager.markNodeUnresponsive("nodeA");
        gossipManager.markNodeUnresponsive("nodeA");
        Map<String, MembershipEntry> m2 = gossipManager.getMembershipTable();
        assertEquals(MembershipState.DOWN, m2.get("nodeA").getState());
        assertTrue(m2.get("nodeA").getFailureCount() >= 3);
    }

    @Test
    void suspectRespondsThenRecovers() {
        gossipManager = new GossipManager(selfNode, db, hashRing, new ArrayList<>());

        HashRingNode nodeB = new HashRingNode("nodeB", "localhost", 8082, 3, 1);
        gossipManager.addToMembershipTable("nodeB", new MembershipEntry(nodeB, MembershipState.SUSPECT, 0));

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
}
