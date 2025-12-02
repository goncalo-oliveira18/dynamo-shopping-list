package sdle.shopping_list.hashring;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

import sdle.shopping_list.hashring.hasher.MD5NodeHasher;
import sdle.shopping_list.hashring.hasher.NodeHasher;

public class HashRing {
    private List<HashRingNode> nodeList = new ArrayList<>();
    private TreeMap<Integer, HashRingNode> ring = new TreeMap<>();
    private NodeHasher hasher = new MD5NodeHasher();
    private int replicationFactor = 3; // Number of nodes in the preference list

    public void addNode(HashRingNode node) {
        nodeList.add(node);
        for (int i = 0; i < node.getNumVirtualNodes(); i++) {
            int hash = hasher.computeHash(node.getNodeId() + "-" + i);
            ring.put(hash, node);
        }
    }

    public void removeNode(HashRingNode node) {
        nodeList.remove(node);
        for (int i = 0; i < node.getNumVirtualNodes(); i++) {
            int hash = hasher.computeHash(node.getNodeId() + "-" + i);
            ring.remove(hash);
        }
    }

    public HashRingNode getNode(String key) {
        if (ring.isEmpty()) return null;
        int hash = hasher.computeHash(key);
        var entry = ring.ceilingEntry(hash);
        if (entry == null) entry = ring.firstEntry();
        return entry.getValue();
    }

    public HashRingNode getNextHashRingNode(HashRingNode node){
        if (ring.isEmpty()) return null;
        int hash = hasher.computeHash(node.getNodeId());
        CircularRingIterator it = new CircularRingIterator(ring, hash);
        return it.next();
    }

    // New method: get preference list of nodes for a key
    public List<HashRingNode> getPreferenceList(String key) {
        List<HashRingNode> preferenceList = new ArrayList<>();
        if (ring.isEmpty()) return preferenceList;
        int hash = hasher.computeHash(key);
        CircularRingIterator it = new CircularRingIterator(ring, hash);
        Set<String> seenNodes = new HashSet<>();
        while (preferenceList.size() < replicationFactor && it.hasNext()) {
            HashRingNode node = it.next();
            if (!seenNodes.contains(node.getNodeId())) {
                preferenceList.add(node);
                seenNodes.add(node.getNodeId());
            }
        }
        return preferenceList;
    }

    public HashRingNode getCoordinator(String key) {
        List<HashRingNode> preferenceList = getPreferenceList(key);
        if (preferenceList.isEmpty()) {
            return null; // No nodes in ring
        }
        return preferenceList.get(0); // First node is the coordinator
    }

    /**
     * Update the ring with a new set of nodes.
     * This is called by GossipManager when membership changes.
     * Efficiently updates by comparing old and new node lists.
     */
    public synchronized void updateNodes(List<HashRingNode> newNodes) {
        // Create a set of new node IDs for quick lookup
        Set<String> newNodeIds = new HashSet<>();
        for (HashRingNode node : newNodes) {
            newNodeIds.add(node.getNodeId());
        }

        // Remove nodes that are no longer in the new list
        List<HashRingNode> toRemove = new ArrayList<>();
        for (HashRingNode node : nodeList) {
            if (!newNodeIds.contains(node.getNodeId())) {
                toRemove.add(node);
            }
        }
        for (HashRingNode node : toRemove) {
            removeNode(node);
        }

        // Add new nodes that weren't in the old list
        Set<String> currentNodeIds = new HashSet<>();
        for (HashRingNode node : nodeList) {
            currentNodeIds.add(node.getNodeId());
        }
        for (HashRingNode node : newNodes) {
            if (!currentNodeIds.contains(node.getNodeId())) {
                addNode(node);
            }
        }

        System.out.println("[HASHRING] Updated with " + nodeList.size() + " physical nodes and " + ring.size() + " virtual nodes");
    }

    /**
     * Get all nodes currently in the ring.
     */
    public synchronized List<HashRingNode> getAllNodes() {
        return new ArrayList<>(nodeList);
    }

    public void printRing() {
        System.out.println("HashRing Nodes:");
        for (var entry : ring.entrySet()) {
            System.out.println(entry.getKey() + " -> " + entry.getValue().getNodeId());
        }
    }

    public int getReplicationFactor() {
        return replicationFactor;
    }

    public void setReplicationFactor(int replicationFactor) {
        this.replicationFactor = replicationFactor;
    }

    /**
     * Return the subset of given keys for which the specified nodeId is the coordinator.
     * For each key compute its hash and directly lookup the ring entry
     * O(m log n).
     * Not used currently...
     */
    public synchronized List<String> getCoordinatorKeysForNode(String nodeId, List<String> keys) {
        List<String> coordinatorKeys = new ArrayList<>();
        if (ring.isEmpty() || keys == null || keys.isEmpty()) return coordinatorKeys;

        for (String key : keys) {
            int hash = hasher.computeHash(key);
            var entry = ring.ceilingEntry(hash);
            if (entry == null) entry = ring.firstEntry();
            if (entry != null && nodeId.equals(entry.getValue().getNodeId())) {
                coordinatorKeys.add(key);
            }
        }
        return coordinatorKeys;
    }
}