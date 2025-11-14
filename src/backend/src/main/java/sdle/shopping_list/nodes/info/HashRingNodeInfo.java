package sdle.shopping_list.nodes.info;

public class HashRingNodeInfo extends ServerNodeInfo implements Comparable<HashRingNodeInfo> {
    private Integer numVirtualNodes;
    private Integer weight;

    public Integer getNumVirtualNodes() {
        return numVirtualNodes;
    }

    public Integer getWeight() {
        return weight;
    }

    public HashRingNodeInfo(String nodeId, Integer numVirtualNodes, Integer weight,
                            String address, int port) {
        super(nodeId, address, port);
        this.numVirtualNodes = numVirtualNodes;
        this.weight = weight;
    }

    @Override
    public int compareTo(HashRingNodeInfo other) {
        if (other == null) return 1;
        if (this.getNodeId() == null && other.getNodeId() == null) return 0;
        if (this.getNodeId() == null) return -1;
        if (other.getNodeId() == null) return 1;
        return this.getNodeId().compareTo(other.getNodeId());
    }

    // It's also good practice to override equals and hashCode consistently with compareTo

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof HashRingNodeInfo)) return false;
        HashRingNodeInfo other = (HashRingNodeInfo) o;
        return this.getNodeId() != null && this.getNodeId().equals(other.getNodeId());
    }

    @Override
    public int hashCode() {
        return getNodeId() == null ? 0 : getNodeId().hashCode();
    }
}
