package sdle.shopping_list.hashring;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

import sdle.shopping_list.hashring.hasher.MD5NodeHasher;
import sdle.shopping_list.hashring.hasher.NodeHasher;

public class HashRing {

    // volatile ensures that when we swap the reference, all threads see it immediately.
    private volatile TreeMap<Integer, HashRingNode> ring;
    private volatile List<HashRingNode> nodeList;

    private final NodeHasher hasher = new MD5NodeHasher();
    private int replicationFactor = 3; 

    /**
     * Public Constructor for the main application startup.
     */
    public HashRing() {
        this.ring = new TreeMap<>();
        this.nodeList = new ArrayList<>();
    }

    /**
     * Private Constructor used ONLY for creating O(1) snapshots.
     */
    private HashRing(TreeMap<Integer, HashRingNode> ring, List<HashRingNode> nodeList, int replicationFactor) {
        this.ring = ring;
        this.nodeList = nodeList;
        this.replicationFactor = replicationFactor;
    }

    /**
     * Returns an instantaneous snapshot of the current ring state.
     * Complexity: O(1)
     */
    public HashRing snapshot() {
        return new HashRing(this.ring, this.nodeList, this.replicationFactor);
    }

    /**
     * Update the ring with a new set of nodes.
     * Strategy: Build new structures entirely, then atomic swap.
     * Complexity: O(N * V) where V is virtual nodes.
     */
    public synchronized void updateNodes(List<HashRingNode> newNodes) {
        // Build the new ring and list from scratch
        TreeMap<Integer, HashRingNode> newRing = new TreeMap<>();
        List<HashRingNode> newNodeList = new ArrayList<>(newNodes);

        for (HashRingNode node : newNodes) {
            for (int i = 0; i < node.getNumVirtualNodes(); i++) {
                int hash = hasher.computeHash(node.getNodeId() + "-" + i);
                newRing.put(hash, node);
            }
        }

        // Atomic Swap (volatile write)
        // Readers will switch to the new ring immediately after this line.
        this.ring = newRing;
        this.nodeList = newNodeList;

        System.out.println("[HASHRING] Updated. Physical: " + nodeList.size() + ", Virtual: " + ring.size());
    }

    public HashRingNode getNode(String key) {
        // Capture local reference for consistency
        TreeMap<Integer, HashRingNode> currentRing = this.ring;
        
        if (currentRing.isEmpty()) return null;
        int hash = hasher.computeHash(key);
        var entry = currentRing.ceilingEntry(hash);
        if (entry == null) entry = currentRing.firstEntry();
        return entry.getValue();
    }

    /**
     * Returns an iterator that starts traversing the ring from the given key's hash.
     * This allows stateful traversal (walking the ring) without resetting the position.
     */
    public java.util.Iterator<HashRingNode> getNodeIterator(String key) {
        TreeMap<Integer, HashRingNode> currentRing = this.ring;
        
        if (currentRing.isEmpty()) {
            return java.util.Collections.emptyIterator();
        }
        
        int hash = hasher.computeHash(key);
        // Create the iterator on the current immutable ring snapshot
        return new CircularRingIterator(currentRing, hash);
    }

    /**
     * Get the next node in the ring for the given key, skipping nodes in nodesToSkip.
     * Returns null if all nodes are skipped.
     */
    public HashRingNode getNextNode(String key, Set<String> nodesToSkip) {
        // Fast Failure: If we have already skipped everyone, give up.
        if (nodesToSkip.size() >= this.getNodeCount()) {
            return null; 
        }

        TreeMap<Integer, HashRingNode> currentRing = this.ring;
        if (currentRing.isEmpty()) return null;

        int hash = hasher.computeHash(key);
        CircularRingIterator it = new CircularRingIterator(currentRing, hash);

        // To prevent infinite loops if the ring changes concurrently,  scan at most the number of virtual nodes.
        int attempts = 0;
        int maxVirtualNodes = currentRing.size();

        while (it.hasNext() && attempts < maxVirtualNodes) {
            HashRingNode node = it.next();
            if (!nodesToSkip.contains(node.getNodeId())) {
                return node;
            }
            
            attempts++;
        }

        return null;
    }

    public List<HashRingNode> getPreferenceList(String key) {
        // Capture local reference for consistency
        TreeMap<Integer, HashRingNode> currentRing = this.ring;
        
        List<HashRingNode> preferenceList = new ArrayList<>();
        if (currentRing.isEmpty()) return preferenceList;
        
        int hash = hasher.computeHash(key);
        
        // Pass the captured reference to the iterator
        CircularRingIterator it = new CircularRingIterator(currentRing, hash);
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
            return null;
        }
        return preferenceList.get(0);
    }

    public synchronized List<HashRingNode> getAllNodes() {
        return new ArrayList<>(this.nodeList);
    }
    
    public int getNodeCount() {
        return this.nodeList.size();
    }
    public List<HashRingNode> getNodes() {
        return new ArrayList<>(this.nodeList);
    }

    public void printRing() {
        TreeMap<Integer, HashRingNode> currentRing = this.ring;
        System.out.println("HashRing Nodes:");
        for (var entry : currentRing.entrySet()) {
            System.out.println(entry.getKey() + " -> " + entry.getValue().getNodeId());
        }
    }

    public int getReplicationFactor() {
        return replicationFactor;
    }

    public void setReplicationFactor(int replicationFactor) {
        this.replicationFactor = replicationFactor;
    }
}