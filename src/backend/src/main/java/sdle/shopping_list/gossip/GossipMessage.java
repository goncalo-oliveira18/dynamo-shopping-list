package sdle.shopping_list.gossip;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.smile.databind.SmileMapper;

import java.util.List;

/**
 * Message sent during gossip containing membership information.
 */
public class GossipMessage {

    @JsonProperty("members")
    private List<MembershipEntry> members;

    @JsonCreator
    public GossipMessage(@JsonProperty("members") List<MembershipEntry> members) {
        this.members = members;
    }

    public List<MembershipEntry> getMembers() {
        return members;
    }

    public void setMembers(List<MembershipEntry> members) {
        this.members = members;
    }

    public String toJson() {
        try {
            ObjectMapper mapper = new ObjectMapper();
            return mapper.writeValueAsString(this);
        } catch (Exception e) {
            throw new RuntimeException("Failed to serialize gossip message", e);
        }
    }

    public static GossipMessage fromJson(String json) {
        try {
            ObjectMapper mapper = new ObjectMapper();
            return mapper.readValue(json, GossipMessage.class);
        } catch (Exception e) {
            throw new RuntimeException("Failed to deserialize gossip message", e);
        }
    }

    public byte[] toBinaryJson() {
        try {
            SmileMapper smileMapper = new SmileMapper();
            return smileMapper.writeValueAsBytes(this);
        } catch (Exception e) {
            throw new RuntimeException("Failed to serialize gossip message to binary", e);
        }
    }

    public static GossipMessage fromBinaryJson(byte[] smileData) {
        try {
            SmileMapper smileMapper = new SmileMapper();
            return smileMapper.readValue(smileData, GossipMessage.class);
        } catch (Exception e) {
            throw new RuntimeException("Failed to deserialize gossip message from binary", e);
        }
    }
}