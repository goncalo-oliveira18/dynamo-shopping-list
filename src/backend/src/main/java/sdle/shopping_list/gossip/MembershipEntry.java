package sdle.shopping_list.gossip;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.smile.databind.SmileMapper;

import sdle.shopping_list.hashring.HashRingNode;

/**
 * Represents a node's membership information including its state and heartbeat.
 */
public class MembershipEntry {
    @JsonProperty("node")
    private HashRingNode node;
    @JsonProperty("state")
    private MembershipState state;
    @JsonProperty("heartbeat")
    private long heartbeat;  // Logical clock / version
    @JsonProperty("lastUpdated")
    private long lastUpdated; // System timestamp for local tracking
    @JsonProperty("failureCount")
    private int failureCount = 0; // Count of consecutive failures
    @JsonProperty("hashes")
    private List<Integer> hashes;

    @JsonCreator
    public MembershipEntry(@JsonProperty("node") HashRingNode node,@JsonProperty("state") MembershipState state,@JsonProperty("heartbeat") long heartbeat, @JsonProperty("hashes") List<Integer> hashes) {
        this.node = node;
        this.state = state;
        this.heartbeat = heartbeat;
        this.lastUpdated = System.currentTimeMillis();
        this.hashes = hashes;
    }

    // Getters and setters
    public HashRingNode getNode() { return node; }
    public void setNode(HashRingNode node) { this.node = node; }
    
    public MembershipState getState() { return state; }
    public void setState(MembershipState state) { this.state = state; }
    
    public long getHeartbeat() { return heartbeat; }
    public void setHeartbeat(long heartbeat) { this.heartbeat = heartbeat; }
    
    public long getLastUpdated() { return lastUpdated; }
    public void setLastUpdated(long lastUpdated) { this.lastUpdated = lastUpdated; }

    public List<Integer> getHashes() { return hashes; }
    public void setHashes(List<Integer> hashes) { this.hashes = hashes; }

    public int getFailureCount() { return failureCount; }
    public void incrementFailure() { failureCount++; }
    public void resetFailure() { failureCount = 0; }

    /**
     * Increments the heartbeat and updates the lastUpdated timestamp.
     */
    public void incrementHeartbeat() {
        this.heartbeat++;
        this.lastUpdated = System.currentTimeMillis();
    }

    /**
     * Returns true if this entry is newer than the other entry.
     * Used during gossip merge to determine which version to keep.
     */
    public boolean isNewerThan(MembershipEntry other) {
        if (other == null) return true;
        if (this.heartbeat != other.heartbeat) {
            return this.heartbeat > other.heartbeat;
        }
        // If heartbeats are equal, prefer UP > SUSPECT > LEAVING > DOWN > LOADED_FROM_DB
        if (this.state != other.state) {
            return this.state.ordinal() < other.state.ordinal();
        }
        return this.hashes.size() > other.hashes.size();
    }

    public String toJson() {
        try {
            ObjectMapper mapper = new ObjectMapper();
            return mapper.writeValueAsString(this);
        } catch (Exception e) {
            throw new RuntimeException("Failed to serialize membership entry", e);
        }
    }

    public static MembershipEntry fromJson(String json) {
        try {
            ObjectMapper mapper = new ObjectMapper();
            return mapper.readValue(json, MembershipEntry.class);
        } catch (Exception e) {
            throw new RuntimeException("Failed to deserialize membership entry", e);
        }
    }

    // Smile binary serialization
    public byte[] toBinaryJson() {
        try {
            SmileMapper smileMapper = new SmileMapper();
            return smileMapper.writeValueAsBytes(this);
        } catch (Exception e) {
            throw new RuntimeException("Failed to serialize membership entry to binary", e);
        }
    }

    // Smile binary deserialization
    public static MembershipEntry fromBinaryJson(byte[] smileData) {
        try {
            SmileMapper smileMapper = new SmileMapper();
            return smileMapper.readValue(smileData, MembershipEntry.class);
        } catch (Exception e) {
            throw new RuntimeException("Failed to deserialize membership entry from binary", e);
        }
    }

    @Override
    public String toString() {
        return "MembershipEntry{nodeId=" + node.getNodeId() + 
               ", state=" + state + ", heartbeat=" + heartbeat + ", hashes=" + hashes + "}";
    }
}