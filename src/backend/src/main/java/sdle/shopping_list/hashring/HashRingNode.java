package sdle.shopping_list.hashring;

public class HashRingNode {
    private String nodeId;
    private String nodeAddress;
    private Integer nodePort;
    private  Integer numVirtualNodes;
    private  Integer weight;

    public HashRingNode(String nodeId, String nodeAddress, Integer nodePort, Integer numVirtualNodes, Integer weight) {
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


}

