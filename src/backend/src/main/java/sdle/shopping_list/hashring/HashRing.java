package sdle.shopping_list.hashring;

import java.util.*;

import sdle.shopping_list.hashring.hasher.MD5NodeHasher;
import sdle.shopping_list.hashring.hasher.NodeHasher;
import sdle.shopping_list.nodes.info.HashRingNodeInfo;


public class HashRing {

    private List<HashRingNodeInfo> nodeList = new ArrayList<>();
    private TreeMap<Integer, HashRingNodeInfo> ring = new TreeMap<>();
    private NodeHasher hasher = new MD5NodeHasher();
    private int replicationFactor = 3; // Number of nodes in the preference list

    public void addNode(HashRingNodeInfo node) {
        nodeList.add(node);
        for (int i = 0; i < node.getNumVirtualNodes(); i++) {
            int hash = hasher.computeHash(node.getNodeId() + "-" + i);
            ring.put(hash, node);
        }
    }

    public void removeNode(HashRingNodeInfo node) {
        nodeList.remove(node);
        for (int i = 0; i < node.getNumVirtualNodes(); i++) {
            int hash = hasher.computeHash(node.getNodeId() + "-" + i);
            ring.remove(hash);
        }
    }

    public HashRingNodeInfo getNode(String key) {
        if (ring.isEmpty()) return null;

        int hash = hasher.computeHash(key);
        var entry = ring.ceilingEntry(hash);
        if (entry == null) entry = ring.firstEntry();

        return entry.getValue();
    }

    // New method: get preference list of nodes for a key
    public List<HashRingNodeInfo> getPreferenceList(String key) {
        List<HashRingNodeInfo> preferenceList = new ArrayList<>();
        if (ring.isEmpty()) return preferenceList;

        int hash = hasher.computeHash(key);
        CircularRingIterator it = new CircularRingIterator(ring, hash);

        Set<String> seenNodes = new HashSet<>();
        while (preferenceList.size() < replicationFactor && it.hasNext()) {
            HashRingNodeInfo node = it.next();
            if (!seenNodes.contains(node.getNodeId())) {
                preferenceList.add(node);
                seenNodes.add(node.getNodeId());
            }
        }

        return preferenceList;
    }

    public HashRingNodeInfo getCoordinator(String key) {
        List<HashRingNodeInfo> preferenceList = getPreferenceList(key);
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

    public List<HashRingNodeInfo> getNodes() {
        return new ArrayList<>(nodeList);
    }
}
