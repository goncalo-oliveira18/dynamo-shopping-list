package sdle.shopping_list.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import sdle.shopping_list.database.DatabaseManager;
import sdle.shopping_list.gossip.GossipManager;
import sdle.shopping_list.gossip.MembershipEntry;
import sdle.shopping_list.gossip.MembershipState;
import sdle.shopping_list.hashring.HashRing;
import sdle.shopping_list.hashring.HashRingNode;

class ZeroMQManagerTimeoutTest {

    @TempDir
    Path tempDir;

    private DatabaseManager db;
    private GossipManager gossipManager;
    private ZeroMQManager zmq;

    @AfterEach
    void tearDown() {
        if (zmq != null) {
            zmq.shutdown();
        }
        if (gossipManager != null) {
            gossipManager.shutdown();
        }
        if (db != null) {
            db.close();
        }
    }

    @Test
    void testGossipPendingRequestTimeoutMarksNodeUnresponsive() throws Exception {
        // Setup DB, hash ring, gossip manager and ZeroMQ manager (no networking start)
        String dbPath = tempDir.resolve("zmq_timeout.db").toString();
        db = new DatabaseManager(dbPath);
        HashRing hashRing = new HashRing();
        HashRingNode self = new HashRingNode("self", "localhost", 9000, 3, 1);
        Map<String, MembershipEntry> membershipTable = new java.util.HashMap<>();
        gossipManager = new GossipManager(self, db, hashRing, membershipTable);

        // Add target node to membership so markNodeUnresponsive has effect
        HashRingNode target = new HashRingNode("nodeX", "localhost", 9001, 3, 1);
        gossipManager.addToMembershipTable("nodeX", new MembershipEntry(target, MembershipState.UP, 0, new ArrayList<>()));

        // Create ZeroMQManager instance (do not call start())
        zmq = new ZeroMQManager(self, db, hashRing, gossipManager);

        // Use reflection to get pendingRequests map
        Field pendingField = ZeroMQManager.class.getDeclaredField("pendingRequests");
        pendingField.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, Object> pendingRequests = (Map<String, Object>) pendingField.get(zmq);

        // Obtain the PendingRequest inner class and constructor
        Class<?> prClass = Class.forName("sdle.shopping_list.network.PendingRequest");
        Constructor<?> ctor = prClass.getDeclaredConstructor(String.class, int.class, CompletableFuture.class, String.class, String.class);
        ctor.setAccessible(true);

        // Create a CompletableFuture and a PendingRequest with type "GOSSIP" for nodeX
        CompletableFuture<String> future = new CompletableFuture<>();
        String reqId = "test-req-timeout";
        Object pendingReq = ctor.newInstance(reqId, 1, future, "nodeX", "GOSSIP");

        // Put into pendingRequests map
        pendingRequests.put(reqId, pendingReq);

        // Sleep longer than REQUEST_TIMEOUT_MS (REQUEST_TIMEOUT_MS is 2000ms in code)
        Thread.sleep(2300);

        // Invoke private checkTimeouts() to trigger timeout handling
        Method checkTimeouts = ZeroMQManager.class.getDeclaredMethod("checkTimeouts");
        checkTimeouts.setAccessible(true);
        checkTimeouts.invoke(zmq);

        // Future should be completed exceptionally due to timeout
        assertTrue(future.isCompletedExceptionally(), "PendingRequest future should be completed exceptionally after timeout");

        // The node should have been marked unresponsive (UP -> SUSPECT)
        var membership = gossipManager.getMembershipTable();
        assertTrue(membership.containsKey("nodeX"));
        assertEquals(MembershipState.SUSPECT, membership.get("nodeX").getState());

        // Pending request should have been removed from map
        assertFalse(pendingRequests.containsKey(reqId));
    }
}
