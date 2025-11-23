package sdle.shopping_list.gossip;

import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import sdle.shopping_list.database.DatabaseManager;
import sdle.shopping_list.hashring.HashRing;
import sdle.shopping_list.hashring.HashRingNode;

/**
 * Manages gossip protocol for cluster membership.
 */
public class GossipManager {
    private final HashRingNode selfNode;
    private final DatabaseManager db;
    private final HashRing hashRing;
    private final Map<String, MembershipEntry> membershipTable;
    private final ScheduledExecutorService scheduler;
    
    private static final long GOSSIP_INTERVAL_MS = 5000; // Gossip every 5 seconds
    private static final int GOSSIP_FANOUT = 3; // Number of nodes to gossip with each round

    public GossipManager(HashRingNode selfNode, DatabaseManager db, HashRing hashRing, List<HashRingNode> seedNodes) {
        this.selfNode = selfNode;
        this.db = db;
        this.hashRing = hashRing;
        this.membershipTable = new ConcurrentHashMap<>();
        this.scheduler = Executors.newScheduledThreadPool(2);
        
        initializeMembership(seedNodes);
    }

    /**
     * Initialize membership table on startup:
     * - Load existing entries from DB as SUSPECT
     * - Add seed nodes as UP (excluding self if seed node)
     * - Add self as UP
     */
    private void initializeMembership(List<HashRingNode> seedNodes) {
        // Add self as UP
        MembershipEntry selfEntry = new MembershipEntry(selfNode, MembershipState.UP, 0);
        membershipTable.put(selfNode.getNodeId(), selfEntry);

        // Load existing membership from database (mark as SUSPECT)
        Map<String, String> storedMembers = db.listMembership();
        for (Map.Entry<String, String> entry : storedMembers.entrySet()) {
            // Skip seed nodes and self
            boolean isSeed = seedNodes.stream()
                .anyMatch(seed -> seed.getNodeId().equals(entry.getKey()));
            boolean isSelf = entry.getKey().equals(selfNode.getNodeId());
            if (isSeed || isSelf) continue;

            System.out.println("[GOSSIP] Loading membership from DB: " + entry.getKey());
            try {
                MembershipEntry memberEntry = MembershipEntry.fromJson(entry.getValue());

                // Ignore DOWN or LEAVING nodes from DB
                if (memberEntry.getState() == MembershipState.DOWN ||
                    memberEntry.getState() == MembershipState.LEAVING) {
                    continue;
                }
                memberEntry.setState(MembershipState.SUSPECT);
                membershipTable.put(entry.getKey(), memberEntry);

                System.out.println("[GOSSIP] Loaded from DB as SUSPECT: " + entry.getKey());
            } catch (Exception e) {
                System.err.println("[GOSSIP] Failed to parse membership entry for " + entry.getKey());
            }
        }

        // Add seed nodes as UP (overriding any SUSPECT state, but excluding self)
        for (HashRingNode seed : seedNodes) {
            if (seed.getNodeId().equals(selfNode.getNodeId())) {
                continue;
            }
            // Always overwrite any previous entry for seed node
            MembershipEntry existing = membershipTable.get(seed.getNodeId());
            long hb = existing != null ? existing.getHeartbeat() : 0;
            MembershipEntry seedEntry = new MembershipEntry(seed, MembershipState.UP, hb);
            membershipTable.put(seed.getNodeId(), seedEntry);
            System.out.println("[GOSSIP] Added seed node as UP: " + seed.getNodeId());
        }
        // Persist initial state
        persistMembership();
        System.out.println("[GOSSIP] Initialized with " + membershipTable.size() + " members");
    }

    /**
     * Start gossip protocol.
     */
    public void start() {
        // Periodic gossip
        scheduler.scheduleAtFixedRate(this::gossipRound, 
            GOSSIP_INTERVAL_MS, GOSSIP_INTERVAL_MS, TimeUnit.MILLISECONDS);

        
        System.out.println("[GOSSIP] Gossip protocol started");
    }

    /**
     * Perform one round of gossip.
     */
    private void gossipRound() {
        try {
            // Select random UP nodes to gossip with
            List<MembershipEntry> targets = selectGossipTargets();
            
            if (targets.isEmpty()) {
                System.out.println("[GOSSIP] No UP nodes to gossip with");
                return;
            }

            // Prepare gossip message with all membership info
            GossipMessage message = new GossipMessage(new ArrayList<>(membershipTable.values()));
            String json = message.toJson();

            // Send gossip to each target
            for (MembershipEntry target : targets) {
                CompletableFuture.runAsync(() -> sendGossip(target, json));
            }
        } catch (Exception e) {
            System.err.println("[GOSSIP] Error in gossip round: " + e.getMessage());
        }
    }

    /**
     * Select random nodes for gossiping.
     * Select from UP nodes, with a small chance to include SUSPECT nodes.
     */
    private List<MembershipEntry> selectGossipTargets() {
        List<MembershipEntry> candidates = membershipTable.values().stream()
            .filter(e -> !e.getNode().getNodeId().equals(selfNode.getNodeId()))
            .filter(e ->
                e.getState() == MembershipState.UP ||
                (e.getState() == MembershipState.SUSPECT && Math.random() < 0.2)
            )
            .collect(Collectors.toList());

        Collections.shuffle(candidates);
        return candidates.stream().limit(GOSSIP_FANOUT).collect(Collectors.toList());
    }


    /**
     * Send gossip message to a node.
     */
    private void sendGossip(MembershipEntry entry, String json) {
        HashRingNode target = entry.getNode();
        try {
            String urlString = "http://" + target.getNodeAddress() + ":" + 
                             target.getNodePort() + "/gossip";
            URL url = new URL(urlString);
            
            HttpURLConnection con = (HttpURLConnection) url.openConnection();
            con.setRequestMethod("POST");
            con.setDoOutput(true);
            con.setRequestProperty("Content-Type", "application/json");
            // Add sender node ID as custom header
            con.setRequestProperty("X-Gossip-Source", selfNode.getNodeId());
            con.setConnectTimeout(2000);
            con.setReadTimeout(2000);

            try (OutputStream os = con.getOutputStream()) {
                os.write(json.getBytes(StandardCharsets.UTF_8));
            }

            int responseCode = con.getResponseCode();
            if (responseCode == 200) {
                // Read response (peer's membership info)
                String response = new String(con.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                GossipMessage responseMsg = GossipMessage.fromJson(response);
                System.out.println("[GOSSIP] Received gossip response from " + target.getNodeId());
                mergeGossip(responseMsg, target.getNodeId());
            }
            con.disconnect();
        } catch (IOException e) {
            System.err.println("[GOSSIP] Failed to gossip with " + target.getNodeId() + ": " + e.getMessage());
            entry.incrementFailure();
            if (entry.getState() == MembershipState.UP && entry.getFailureCount() >= 3) {
                updateMembershipState(entry, MembershipState.SUSPECT);
                System.out.println("[GOSSIP] Marked UP node as SUSPECT: " + target.getNodeId());
                updateHashRing();
            }
            else if (entry.getState() == MembershipState.SUSPECT && entry.getFailureCount() >= 6) {
                updateMembershipState(entry, MembershipState.DOWN);
                System.out.println("[GOSSIP] Marked SUSPECT node as DOWN: " + target.getNodeId());
                // No need to update hash ring - SUSPECT nodes are not in it
            }
        }
    }

    /**
     * Handle incoming gossip from a peer.
     * Returns our membership table as response.
     */
    public GossipMessage handleIncomingGossip(GossipMessage incomingMsg, String sourceNodeId) {
        mergeGossip(incomingMsg, sourceNodeId);
        System.out.println("[GOSSIP] Handled incoming gossip from " + sourceNodeId);
        return new GossipMessage(new ArrayList<>(membershipTable.values()));
    }

    /**
     * Merge incoming gossip with local membership table.
     */
    private synchronized void mergeGossip(GossipMessage incomingMsg, String sourceNodeId) {
        boolean changed = false;
        Set<String> newlyAddedNodes = new HashSet<>();
        System.out.println("[GOSSIP] Merging gossip from " + sourceNodeId);
        

        for (MembershipEntry incoming : incomingMsg.getMembers()) {
            System.out.println("[GOSSIP] Processing incoming membership entry: " + incoming);
            String nodeId = incoming.getNode().getNodeId();
            
            // Skip self - never add own entry to membership table
            if (nodeId.equals(selfNode.getNodeId())) {
                continue;
            }
            
            MembershipEntry existing = membershipTable.get(nodeId);
            
            // Check if this is a new UP node
            boolean isNewUpNode = (existing == null || existing.getState() != MembershipState.UP) 
                                  && incoming.getState() == MembershipState.UP;
            
            if (existing == null || incoming.isNewerThan(existing)) {
                membershipTable.put(nodeId, incoming);
                changed = true;
                System.out.println("[GOSSIP] Updated membership: " + incoming);
                
                if (isNewUpNode) {
                    newlyAddedNodes.add(nodeId);
                }
            }
        }

        // Mark the source node as UP (it just gossiped with us)
        // Only if it's not self (shouldn't happen, but safeguard)
        if (!sourceNodeId.equals(selfNode.getNodeId())) {
            MembershipEntry source = membershipTable.get(sourceNodeId);
            if (source != null && (source.getState() == MembershipState.SUSPECT || source.getState() == MembershipState.DOWN)) {
                updateMembershipState(source, MembershipState.UP);
                System.out.println("[GOSSIP] Promoted " + sourceNodeId + " to UP");
                newlyAddedNodes.add(sourceNodeId);
                changed = true;
            }
        }

        if (changed) {
            updateHashRing();
            persistMembership();
            
            // Handle key redistribution for newly added UP nodes
            if (!newlyAddedNodes.isEmpty()) {
                handleNewNodesJoined(newlyAddedNodes);
            }
        }
    }

    /**
     * Handle key redistribution when new nodes join the cluster.
     * For each key we own, check if it should be transferred to the new node.
     */
    private void handleNewNodesJoined(Set<String> newNodeIds) {
        System.out.println("[GOSSIP] Handling key redistribution for new nodes: " + newNodeIds);
        
        // Get all application keys (non-membership keys) from database
        List<String> allKeys = db.listApplicationKeys();
        System.out.println("[GOSSIP] Total application keys to check: " + allKeys.size());
        for (String key : allKeys) {
            // Get the new preference list for this key
            List<HashRingNode> newPreferenceList = hashRing.getPreferenceList(key);
            
            if (newPreferenceList.isEmpty()) {
                System.out.println("[GOSSIP] Preference list is empty for key '" + key + "'");
                continue;
            }
            
            // Check if any of the nodes in the new preference list are newly added
            boolean prefListContainsNewNode = newPreferenceList.stream()
                .anyMatch(node -> newNodeIds.contains(node.getNodeId()));
            
            if (!prefListContainsNewNode) {
                System.out.println("[GOSSIP] Key '" + key + "' is not affected by new nodes");
                continue; // This key is not affected by the new nodes
            }
            
            // Check if we (self) are still in the preference list
            boolean selfInPrefList = newPreferenceList.stream()
                .anyMatch(node -> node.getNodeId().equals(selfNode.getNodeId()));
            
            if (!selfInPrefList) {
                // We are no longer in the preference list, delete the key
                System.out.println("[GOSSIP] Deleting key '" + key + "' - no longer in preference list");
                db.delete(key);
                // TODO: Check if there is no problem in not transfering keys when self is not in new pref list (e.g if 3 new nodes join at once)
                // For now, transfer even if not in the list anymore
                // continue;
            }
            
            // All the nodes that remain in the preference list will transfer the key to the new nodes
            // TODO: Optimize so only one node transfers the key? (Coordinator - need efficient logic to know which keys is coordinating)
            // TODO: Or CRDT logic in replica PUT 
            // Find which new node(s) should receive this key
            for (HashRingNode node : newPreferenceList) {
                if (newNodeIds.contains(node.getNodeId())) {
                    // Transfer key to new node
                    String value = db.get(key);
                    if (value != null) {
                        transferKeyToNode(node, key, value);
                    }
                }
            }
        }
    }

    /**
     * Transfer a key-value pair to another node via replica PUT.
     */
    private void transferKeyToNode(HashRingNode targetNode, String key, String value) {
        System.out.println("[GOSSIP] Transferring key '" + key + "' to node " + targetNode.getNodeId());
        
        try {
            String urlString = "http://" + targetNode.getNodeAddress() + ":" + 
                             targetNode.getNodePort() + "/replica/put?key=" + key;
            URL url = new URL(urlString);
            
            HttpURLConnection con = (HttpURLConnection) url.openConnection();
            con.setRequestMethod("PUT");
            con.setDoOutput(true);
            con.setRequestProperty("Content-Type", "application/json");
            con.setConnectTimeout(2000);
            con.setReadTimeout(2000);

            try (OutputStream os = con.getOutputStream()) {
                os.write(value.getBytes(StandardCharsets.UTF_8));
            }

            int responseCode = con.getResponseCode();
            if (responseCode == 200) {
                System.out.println("[GOSSIP] Successfully transferred key '" + key + "' to " + targetNode.getNodeId());
            } else {
                System.err.println("[GOSSIP] Failed to transfer key '" + key + "' to " + 
                                 targetNode.getNodeId() + " - HTTP " + responseCode);
            }
            con.disconnect();
        } catch (IOException e) {
            System.err.println("[GOSSIP] Error transferring key '" + key + "' to " + 
                             targetNode.getNodeId() + ": " + e.getMessage());
        }
    }

    /**
     * Update HashRing with current UP nodes only.
     */
    private void updateHashRing() {
        List<HashRingNode> upNodes = membershipTable.values().stream()
            .filter(e -> e.getState() == MembershipState.UP)
            .map(MembershipEntry::getNode)
            .collect(Collectors.toList());
        
        hashRing.updateNodes(upNodes);
        System.out.println("[GOSSIP] HashRing updated with " + upNodes.size() + " UP nodes");
    }

    /**
     * Persist current membership state to database.
     */
    private void persistMembership() {
        for (Map.Entry<String, MembershipEntry> entry : membershipTable.entrySet()) {
            db.putMembership(entry.getKey(), entry.getValue().toJson());
        }
    }

    /**
     * Update a single membership entry in both the database and the membership table.
     */
    public void updateMembershipState(MembershipEntry entry, MembershipState newState) {
        entry.setState(newState);
        entry.incrementHeartbeat();
        db.putMembership(entry.getNode().getNodeId(), entry.toJson());
    }
    /**
     * Graceful shutdown: mark self as LEAVING, gossip to peers, transfer data.
     */
    public void shutdown() {
        System.out.println("[GOSSIP] Starting graceful shutdown...");

        // Gossip LEAVING state to all UP nodes
        List<MembershipEntry> upNodes = membershipTable.values().stream()
            .filter(e -> e.getState() == MembershipState.UP)
            .filter(e -> !e.getNode().getNodeId().equals(selfNode.getNodeId()))
            .collect(Collectors.toList());

        GossipMessage leavingMsg = new GossipMessage(new ArrayList<>(membershipTable.values()));
        String json = leavingMsg.toJson();

        for (MembershipEntry target : upNodes) {
            sendGossip(target, json);
        }

        // Shut down scheduler
        scheduler.shutdown();
        try {
            scheduler.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            scheduler.shutdownNow();
        }

        System.out.println("[GOSSIP] Shutdown complete");
    }

    /**
     * Get list of UP nodes only (for routing).
     */
    public List<HashRingNode> getUpNodes() {
        return membershipTable.values().stream()
            .filter(e -> e.getState() == MembershipState.UP)
            .map(MembershipEntry::getNode)
            .collect(Collectors.toList());
    }

    public Map<String, MembershipEntry> getMembershipTable() {
        return new HashMap<>(membershipTable);
    }

    // HACK: For testing purposes: add entry directly
    public void addToMembershipTable(String nodeId, MembershipEntry entry){
        membershipTable.put(nodeId, entry);
    }
}