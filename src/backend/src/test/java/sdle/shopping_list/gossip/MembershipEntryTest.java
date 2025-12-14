package sdle.shopping_list.gossip;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

import sdle.shopping_list.hashring.HashRingNode;

import java.util.ArrayList;

class MembershipEntryTest {

    @Test
    void testIncrementHeartbeat() {
        HashRingNode node = new HashRingNode("node1", "localhost", 8080, 3, 1);
        MembershipEntry entry = new MembershipEntry(node, MembershipState.UP, 0, new ArrayList<>());
        
        long initialHeartbeat = entry.getHeartbeat();
        long initialTimestamp = entry.getLastUpdated();
        
        entry.incrementHeartbeat();
        
        assertEquals(initialHeartbeat + 1, entry.getHeartbeat());
        assertTrue(entry.getLastUpdated() >= initialTimestamp);
    }

    @Test
    void testIsNewerThanWithHigherHeartbeat() {
        HashRingNode node = new HashRingNode("node1", "localhost", 8080, 3, 1);
        MembershipEntry entry1 = new MembershipEntry(node, MembershipState.UP, 5, new ArrayList<>());
        MembershipEntry entry2 = new MembershipEntry(node, MembershipState.UP, 3, new ArrayList<>());
        
        assertTrue(entry1.isNewerThan(entry2));
        assertFalse(entry2.isNewerThan(entry1));
    }

    @Test
    void testIsNewerThanWithSameHeartbeatDifferentStates() {
        HashRingNode node = new HashRingNode("node1", "localhost", 8080, 3, 1);
        MembershipEntry upEntry = new MembershipEntry(node, MembershipState.UP, 5, new ArrayList<>());
        MembershipEntry suspectEntry = new MembershipEntry(node, MembershipState.SUSPECT, 5, new ArrayList<>());
        MembershipEntry leavingEntry = new MembershipEntry(node, MembershipState.LEAVING, 5, new ArrayList<>());
        
        // UP (ordinal 0) < SUSPECT (ordinal 1) < LEAVING (ordinal 2)
        assertTrue(upEntry.isNewerThan(suspectEntry));
        assertTrue(suspectEntry.isNewerThan(leavingEntry));
        assertFalse(suspectEntry.isNewerThan(upEntry));
    }

    @Test
    void testIsNewerThanWithNull() {
        HashRingNode node = new HashRingNode("node1", "localhost", 8080, 3, 1);
        MembershipEntry entry = new MembershipEntry(node, MembershipState.UP, 0, new ArrayList<>());
        
        assertTrue(entry.isNewerThan(null));
    }

    @Test
    void testFailureCount() {
        HashRingNode node = new HashRingNode("node1", "localhost", 8080, 3, 1);
        MembershipEntry entry = new MembershipEntry(node, MembershipState.UP, 0, new ArrayList<>());
        
        assertEquals(0, entry.getFailureCount());
        
        entry.incrementFailure();
        assertEquals(1, entry.getFailureCount());
        
        entry.incrementFailure();
        entry.incrementFailure();
        assertEquals(3, entry.getFailureCount());
        
        entry.resetFailure();
        assertEquals(0, entry.getFailureCount());
    }

    @Test
    void testJsonSerialization() {
        HashRingNode node = new HashRingNode("node1", "localhost", 8080, 3, 1);
        MembershipEntry entry = new MembershipEntry(node, MembershipState.UP, 42, new ArrayList<>());
        
        String json = entry.toJson();
        assertNotNull(json);
        assertTrue(json.contains("node1"));
        assertTrue(json.contains("UP"));
        
        MembershipEntry deserialized = MembershipEntry.fromJson(json);
        assertNotNull(deserialized);
        assertEquals(entry.getNode().getNodeId(), deserialized.getNode().getNodeId());
        assertEquals(entry.getState(), deserialized.getState());
        assertEquals(entry.getHeartbeat(), deserialized.getHeartbeat());
    }

    @Test
    void testToString() {
        HashRingNode node = new HashRingNode("node1", "localhost", 8080, 3, 1);
        MembershipEntry entry = new MembershipEntry(node, MembershipState.SUSPECT, 10, new ArrayList<>());
        
        String str = entry.toString();
        assertTrue(str.contains("node1"));
        assertTrue(str.contains("SUSPECT"));
        assertTrue(str.contains("10"));
    }
}
