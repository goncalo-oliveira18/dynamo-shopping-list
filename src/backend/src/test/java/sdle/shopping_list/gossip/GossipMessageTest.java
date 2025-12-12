package sdle.shopping_list.gossip;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

import sdle.shopping_list.hashring.HashRingNode;

class GossipMessageTest {

    @Test
    void testEmptyGossipMessage() {
        GossipMessage message = new GossipMessage(new ArrayList<>());
        
        assertNotNull(message.getMembers());
        assertTrue(message.getMembers().isEmpty());
    }

    @Test
    void testGossipMessageWithMembers() {
        HashRingNode node1 = new HashRingNode("node1", "localhost", 8080, 3, 1);
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 3, 1);
        
        List<MembershipEntry> members = new ArrayList<>();
        members.add(new MembershipEntry(node1, MembershipState.UP, 5, new ArrayList<>()));
        members.add(new MembershipEntry(node2, MembershipState.SUSPECT, 3, new ArrayList<>()));
        
        GossipMessage message = new GossipMessage(members);
        
        assertEquals(2, message.getMembers().size());
    }

    @Test
    void testJsonSerialization() {
        HashRingNode node1 = new HashRingNode("node1", "localhost", 8080, 3, 1);
        HashRingNode node2 = new HashRingNode("node2", "localhost", 8081, 3, 1);
        
        List<MembershipEntry> members = new ArrayList<>();
        members.add(new MembershipEntry(node1, MembershipState.UP, 5, new ArrayList<>()));
        members.add(new MembershipEntry(node2, MembershipState.SUSPECT, 3, new ArrayList<>()));
        
        GossipMessage message = new GossipMessage(members);
        String json = message.toJson();
        
        assertNotNull(json);
        assertTrue(json.contains("node1"));
        assertTrue(json.contains("node2"));
        
        GossipMessage deserialized = GossipMessage.fromJson(json);
        assertNotNull(deserialized);
        assertEquals(2, deserialized.getMembers().size());
        
        assertEquals("node1", deserialized.getMembers().get(0).getNode().getNodeId());
        assertEquals(MembershipState.UP, deserialized.getMembers().get(0).getState());
        assertEquals(5, deserialized.getMembers().get(0).getHeartbeat());
    }
}
