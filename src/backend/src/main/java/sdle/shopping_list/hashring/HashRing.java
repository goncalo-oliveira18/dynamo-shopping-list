package sdle.shopping_list.hashring;

import java.util.*;
import sdle.shopping_list.hashring.hasher.NodeHasher;
import sdle.shopping_list.hashring.MD5NodeHasher;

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
}
