package sdle.shopping_list.hashring;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Objects;

public class HashRingNode {
    @JsonProperty("nodeId")
    private String nodeId;
    @JsonProperty("nodeAddress")
    private String nodeAddress;
    @JsonProperty("nodePort")
    private Integer nodePort;
    @JsonProperty("numVirtualNodes")
    private Integer numVirtualNodes;
    @JsonProperty("weight")
    private Integer weight;

    @JsonCreator
    public HashRingNode(@JsonProperty("nodeId") String nodeId,@JsonProperty("nodeAddress") String nodeAddress,@JsonProperty("nodePort") Integer nodePort,@JsonProperty("numVirtualNodes") Integer numVirtualNodes,@JsonProperty("weight") Integer weight) {
        this.nodeId = nodeId;
        this.nodeAddress = nodeAddress;
        this.nodePort = nodePort;
        this.numVirtualNodes = numVirtualNodes;
        this.weight = weight;
    }

    public void setNodeAddress(String nodeAddress) {
        this.nodeAddress = nodeAddress;
    }

    public String getNodeAddress() {
        return nodeAddress;
    }

    public void setNodePort(Integer nodePort) {
        this.nodePort = nodePort;
    }

    public Integer getNodePort() {
        return nodePort;
    }

    public void setNodeId(String nodeId) {
        this.nodeId = nodeId;
    }

    public String getNodeId() {
        return nodeId;
    }

    public void setNumVirtualNodes(Integer numVirtualNodes) {
        this.numVirtualNodes = numVirtualNodes;
    }

    public Integer getNumVirtualNodes() {
        return numVirtualNodes;
    }

    public void setWeight(Integer weight) {
        this.weight = weight;
    }

    public Integer getWeight() {
        return weight;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        HashRingNode that = (HashRingNode) o;
        return Objects.equals(nodeId, that.nodeId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(nodeId);
    }

    @Override
    public String toString() {
        return "HashRingNode{" +
               "nodeId='" + nodeId + '\'' +
               ", address='" + nodeAddress + ":" + nodePort + '\'' +
               '}';
    }
}

