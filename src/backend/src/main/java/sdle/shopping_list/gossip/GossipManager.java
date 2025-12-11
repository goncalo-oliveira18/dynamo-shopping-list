package sdle.shopping_list.gossip;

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
import sdle.shopping_list.network.ZeroMQManager;

/**
 * Manages gossip protocol for cluster membership.
 */
public class GossipManager {

    private final HashRingNode selfNode;
    private final DatabaseManager db;
    private final HashRing hashRing;
    private final Map<String, MembershipEntry> membershipTable;
    private final ScheduledExecutorService scheduler;

    private ZeroMQManager zmqManager; // Add this field

    private static final int GOSSIP_FANOUT = 3; // Number of nodes to gossip with each round
    private static final boolean GOSSIP_VERBOSE = true; // Enable verbose logging

    public GossipManager(HashRingNode selfNode, DatabaseManager db, HashRing hashRing, List<HashRingNode> seedNodes) {
        this.selfNode = selfNode;
        this.db = db;
        this.hashRing = hashRing;
        this.membershipTable = new ConcurrentHashMap<>();
        this.scheduler = Executors.newScheduledThreadPool(2);

        initializeMembership(seedNodes);
    }

    /**
     * Set ZeroMQ manager reference (called after both managers are
     * constructed).
     */
    public void setZmqManager(ZeroMQManager zmqManager) {
        this.zmqManager = zmqManager;
    }

    /**
     * Initialize membership table on startup: - Load existing entries from DB
     * as SUSPECT - Add seed nodes as UP (excluding self if seed node) - Add
     * self as UP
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
            if (isSeed || isSelf) {
                continue;
            }

            if (GOSSIP_VERBOSE) {
                System.out.println("[GOSSIP] Loading membership from DB: " + entry.getKey());
            }
            try {
                MembershipEntry memberEntry = MembershipEntry.fromJson(entry.getValue());

                // Ignore DOWN or LEAVING nodes from DB
                if (memberEntry.getState() == MembershipState.DOWN
                        || memberEntry.getState() == MembershipState.LEAVING) {
                    continue;
                }
                memberEntry.setState(MembershipState.LOADED_FROM_DB);
                memberEntry.setHeartbeat(0);
                membershipTable.put(entry.getKey(), memberEntry);

                if (GOSSIP_VERBOSE) {
                    System.out.println("[GOSSIP] Loaded from DB as LOADED_FROM_DB: " + entry.getKey());
                }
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
            if (GOSSIP_VERBOSE) {
                System.out.println("[GOSSIP] Added seed node as UP: " + seed.getNodeId());
            }
        }
        // Persist initial state
        persistMembership();
        if (GOSSIP_VERBOSE) {
            System.out.println("[GOSSIP] Initialized with " + membershipTable.size() + " members");
        }
    }

    /**
     * Called after ZMQ Manager is set to perform initial maintenance:
     * Restore any hinted handoffs for nodes we know are UP (seed nodes)
     * For the other nodes (LOADED_FROM_DB), we wait for them to gossip with us first.
     */
    public void performStartupMaintenance(List<HashRingNode> seedNodes) {
        if (zmqManager == null) return;

        Set<String> upNodes = seedNodes.stream()
            .map(e -> e.getNodeId())
            .collect(Collectors.toSet());

        // Don't try to restore to self
        upNodes.remove(selfNode.getNodeId());

        if (!upNodes.isEmpty()) {
            if (GOSSIP_VERBOSE) {
                System.out.println("[GOSSIP] Performing startup handoff check for: " + upNodes);
            }
            try {
                handleRecoveredNodes(upNodes);
            } catch (Exception e) {
                System.err.println("[GOSSIP] Error during startup handoff restoration: " + e.getMessage());
            }
        }
    }

    /**
     * Handle incoming gossip from a peer. Returns our membership table as
     * response.
     */
    public GossipMessage handleIncomingGossip(GossipMessage incomingMsg, String sourceNodeId) {
        try {
            mergeGossip(incomingMsg, sourceNodeId);
            if (GOSSIP_VERBOSE) {
                System.out.println("[GOSSIP] Handled incoming gossip from " + sourceNodeId);
            }
        } catch (Exception e) {
            // Handle or log the exception, or wrap it in a runtime exception
            System.err.println("Error handling gossip: " + e.getMessage());
            e.printStackTrace();
            // Decide what to return if error occurs, maybe null or empty GossipMessage
            return new GossipMessage(new ArrayList<>());
        }
        return new GossipMessage(new ArrayList<>(membershipTable.values()));
    }


    /**
     * Merge incoming gossip with local membership table.
     */
    private synchronized void mergeGossip(GossipMessage incomingMsg, String sourceNodeId) throws Exception {
        boolean ringChanged = false;
        Set<String> newlyAddedNodes = new HashSet<>();
        Set<String> recoveredNodes = new HashSet<>();
        if (GOSSIP_VERBOSE) {
            System.out.println("[GOSSIP] Merging gossip from " + sourceNodeId);
        }

        for (MembershipEntry incoming : incomingMsg.getMembers()) {
            if (GOSSIP_VERBOSE) {
                System.out.println("[GOSSIP] Processing incoming membership entry: " + incoming);
            }
            String nodeId = incoming.getNode().getNodeId();

            MembershipEntry existing = membershipTable.get(nodeId);

            if (existing == null || incoming.isNewerThan(existing) || incoming.getState() == MembershipState.LEAVING) {

                // isNewUpNode: flag that indicates the need to rebalance keys
                // whether because a node didn't exist or was DOWN, and now will be UP
                boolean isNewUpNode = (existing == null || existing.getState() == MembershipState.DOWN || existing.getState() == MembershipState.LOADED_FROM_DB)
                        && incoming.getState() == MembershipState.UP;

                // isRecoveredNode: flag that triggers hinted handoff restoration check
                // Used when a node transitions from SUSPECT
                // or LOADED_FROM_DB to UP (to handle when a node comes back online after failure and had hinted handoffs stored)
                boolean isRecoveredNode = existing != null 
                        && ((existing.getState() == MembershipState.SUSPECT 
                        && incoming.getState() == MembershipState.UP)
                        || (existing.getState() == MembershipState.LOADED_FROM_DB 
                        && incoming.getState() == MembershipState.UP));

                boolean isNewDownNode = (existing != null
                        && (existing.getState() == MembershipState.UP || existing.getState() == MembershipState.SUSPECT))
                        && incoming.getState() == MembershipState.DOWN;

                // ringChanged: flag to trigger hash ring update and persistence
                // necessary if isNewUpNode or node going DOWN
                if (!ringChanged) {
                    ringChanged = isNewUpNode || isNewDownNode || incoming.getState() == MembershipState.LEAVING;
                }

                if (nodeId.equals(selfNode.getNodeId()) || nodeId.equals(sourceNodeId)) {
                    // Make sure we never demote ourselves
                    // And source node is UP if (it just gossiped with us), if not LEAVING
                    if(incoming.getState() != MembershipState.LEAVING) {
                        updateMembershipState(incoming, MembershipState.UP);
                    }
                    // If the node that contacted us is LEAVING, mark it as DOWN
                    // We need the difference between LEAVING and DOWN when merging gossip
                    //  to avoid marking the node that contacted us as UP
                    else updateMembershipState(incoming, MembershipState.DOWN);
                }
                membershipTable.put(nodeId, incoming);

                if (GOSSIP_VERBOSE) {
                    System.out.println("[GOSSIP] Updated membership: " + incoming);
                }
                if (isNewUpNode) {
                    newlyAddedNodes.add(nodeId);
                }
                if (isRecoveredNode) {
                    recoveredNodes.add(nodeId);
                }
            }
        }

        if (ringChanged) {
            // Handle key redistribution for newly added UP nodes or nodes going DOWN
            handleTopologyChange();
        }
        
        // Handle hinted handoff restoration for recovered nodes (SUSPECT -> UP)
        if (!recoveredNodes.isEmpty()) {
            handleRecoveredNodes(recoveredNodes);
        }
    }

    /**
     * Handle hinted handoff restoration when nodes recover from SUSPECT to UP state.
     * This sends all stored hinted handoffs back to the recovered nodes.
     */
    private void handleRecoveredNodes(Set<String> recoveredNodeIds) throws Exception {
        for (String nodeId : recoveredNodeIds) {
            zmqManager.restoreHintedHandoff(nodeId);
        }
    }

    /**
     * Handles any topology change (Join, Leave, Failure).
     * Calculates the difference between Old and New rings to minimize traffic.
     */
    private synchronized void handleTopologyChange() {
        // 1. SNAPSHOT: Capture the state of the ring BEFORE the update
        HashRing oldRing = this.hashRing.snapshot();

        // 2. UPDATE: Apply the changes to the live ring
        // (This updates the internal TreeMap of 'this.hashRing')
        updateHashRing();
        persistMembership();

        // 3. ASYNC REBALANCE: Calculate diffs and sync
        CompletableFuture.runAsync(() -> {
            List<String> allKeys = db.listApplicationKeys();

            for (String key : allKeys) {
                // Get the preference lists from BOTH rings
                List<HashRingNode> oldPrefList = oldRing.getPreferenceList(key);
                List<HashRingNode> newPrefList = hashRing.getPreferenceList(key);

                if (newPrefList.isEmpty()) continue;
                HashRingNode newCoordinator = newPrefList.get(0);

                // --- RESPONSIBILITY CHECK (The "First Survivor" Rule) ---
                // We cannot rely on the New Coordinator because they might be a newly joined node
                // Instead, the First UP node from the OLD preference list is responsible
                // for copying data to the new nodes.

                boolean amIResponsible = false;

                // 1. If Old List is empty (Cluster startup), no one is responsible
                if (oldPrefList.isEmpty()) {
                    continue; // No data to transfer
                } else {
                    // 2. Iterate through the OLD list to find the first "survivor"
                    for (HashRingNode oldNode : oldPrefList) {
                        // Check if this old node is currently UP
                        if (oldNode.getNodeId().equals(selfNode.getNodeId())) {
                            amIResponsible = true;
                            break;
                        }
                        MembershipEntry entry = membershipTable.get(oldNode.getNodeId());
                        boolean isUp = (entry != null && entry.getState() == MembershipState.UP);

                        if (isUp) {
                            // I found someone else who is UP and has higher priority (earlier in old list).
                            // They will handle it. I can relax.
                            amIResponsible = false;
                            break;
                        }
                        // If node isn't UP, we continue loop to the next replica (Backup takes over)
                    }
                }

                if (!amIResponsible) {
                    continue; // Not my job
                }

                // --- CALCULATE DIFF ---
                // Which nodes are in the New List but were NOT in the Old List?
                // These are the only ones that need the data.
                Set<String> oldNodeIds = oldPrefList.stream()
                    .map(HashRingNode::getNodeId)
                    .collect(Collectors.toSet());

                List<HashRingNode> targetNodes = new ArrayList<>();
                for (HashRingNode node : newPrefList) {
                    // If node wasn't in the list before, it needs the data
                    if (!oldNodeIds.contains(node.getNodeId())) {
                        targetNodes.add(node);
                    }
                }

                // --- EXECUTE TRANSFER ---
                if (!targetNodes.isEmpty()) {
                    String value = db.get(key);
                    for (HashRingNode target : targetNodes) {
                        // Skip self (obviously)
                        if (target.getNodeId().equals(selfNode.getNodeId())) continue;

                        if (GOSSIP_VERBOSE) {
                            System.out.println("[REBALANCE] Sending key " + key + " to NEW replica " + target.getNodeId());
                        }

                        if (zmqManager == null) {
                            System.err.println("[GOSSIP] ZeroMQManager not set, cannot transfer key");
                            return;
                        }

                        // Send REBALANCE_PUT
                        // Note: If this was triggered by a Node Leave, we are 'restoring' redundancy.
                        // If triggered by Node Join, we are 'offloading' or 'copying' data.
                        zmqManager.sendRebalancePut(target.getNodeId(), key, value);
                    }
                }
            }
        });
    }

    /**
     * Update HashRing with current UP and SUSPECT nodes only.
     */
    private void updateHashRing() {
        List<HashRingNode> upNodes = membershipTable.values().stream()
                .filter(e -> e.getState() == MembershipState.UP || e.getState() == MembershipState.SUSPECT)
                .map(MembershipEntry::getNode)
                .collect(Collectors.toList());

        hashRing.updateNodes(upNodes);
        if (GOSSIP_VERBOSE) {
            System.out.println("[GOSSIP] HashRing updated with " + upNodes.size() + " UP nodes");
        }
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
     * Update a single membership entry in both the database and the membership
     * table.
     */
    public void updateMembershipState(MembershipEntry entry, MembershipState newState) {
        if( entry.getState() == newState) {
            return; // No change
        }
        entry.setState(newState);
        entry.incrementHeartbeat();
        db.putMembership(entry.getNode().getNodeId(), entry.toJson());
    }

    /**
     * Graceful shutdown: mark self as DOWN, gossip to peers immediately.
     */
    public void shutdown() {
        if (GOSSIP_VERBOSE) {
            System.out.println("[GOSSIP] Starting graceful shutdown...");
        }

        // 1. Mark self as DOWN
        MembershipEntry selfEntry = membershipTable.get(selfNode.getNodeId());
        if (selfEntry != null) {
            // Increment heartbeat to ensure this "LEAVING" message overrides any recent "UP" messages
            updateMembershipState(selfEntry, MembershipState.LEAVING);
        }

        // Force an immediate broadcast of this new state
        if (zmqManager != null) {
            zmqManager.sendShutdownGossip();
        }

        // Shut down scheduler
        scheduler.shutdown();
        try {
            scheduler.awaitTermination(1, TimeUnit.SECONDS); // Reduced timeout
        } catch (InterruptedException e) {
            scheduler.shutdownNow();
        }

        if (GOSSIP_VERBOSE) {
            System.out.println("[GOSSIP] Shutdown complete");
        }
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
    public void addToMembershipTable(String nodeId, MembershipEntry entry) {
        membershipTable.put(nodeId, entry);
    }

    /**
     * Mark a node as responsive (promote SUSPECT to UP).
     */
    public synchronized void markNodeResponsive(String nodeId) {
        try {
            if (nodeId.equals(selfNode.getNodeId())) {
                return;
            }

            MembershipEntry entry = membershipTable.get(nodeId);
            if (entry != null && entry.getState() != MembershipState.UP) {
                MembershipState previousState = entry.getState();
                updateMembershipState(entry, MembershipState.UP);
                entry.resetFailure();
                if (previousState != MembershipState.SUSPECT) {
                    updateHashRing();
                }
                persistMembership();

                handleTopologyChange();

                if (previousState == MembershipState.SUSPECT) {
                    Set<String> recoveredNodes = new HashSet<>();
                    recoveredNodes.add(nodeId);
                    handleRecoveredNodes(recoveredNodes);
                }

                if (GOSSIP_VERBOSE) {
                    System.out.println("[GOSSIP] Node " + nodeId + " promoted to UP from " + previousState);
                }
            }
        } catch (Exception e) {
            // Log or handle exceptions here, or throw a RuntimeException if you want to fail fast
            System.err.println("Error marking node responsive: " + e.getMessage());
            e.printStackTrace();
            // You may also want to rethrow as unchecked exception if appropriate
            // throw new RuntimeException(e);
        }
    }


    /**
     * Mark a node as unresponsive (UP -> SUSPECT -> DOWN or increment failure
     * count).
     */
    public synchronized void markNodeUnresponsive(String nodeId) {
        if (nodeId.equals(selfNode.getNodeId())) {
            return;
        }

        MembershipEntry entry = membershipTable.get(nodeId);
        if (entry == null) {
            return;
        }

        entry.incrementFailure();

        if (entry.getState() == MembershipState.UP && entry.getFailureCount() >= 1) {
            updateMembershipState(entry, MembershipState.SUSPECT);
            if (GOSSIP_VERBOSE) {
                System.out.println("[GOSSIP] Marked node as SUSPECT: " + nodeId);
            }
        } else if (entry.getState() == MembershipState.SUSPECT && entry.getFailureCount() >= 100) {
            updateMembershipState(entry, MembershipState.DOWN);
            if (GOSSIP_VERBOSE) {
                System.out.println("[GOSSIP] Marked node as DOWN: " + nodeId);
            }
            updateHashRing();
            persistMembership();
        } else if (entry.getState() == MembershipState.LOADED_FROM_DB && entry.getFailureCount() >= 3) {
            updateMembershipState(entry, MembershipState.DOWN);
            if (GOSSIP_VERBOSE) {
                System.out.println("[GOSSIP] Marked node as DOWN from LOADED_FROM_DB: " + nodeId);
            }
            updateHashRing();
            persistMembership();
        }
    }

    /**
     * Select gossip targets (exposed for ZMQ manager).
     */
    public List<MembershipEntry> selectGossipTargets() {
        List<MembershipEntry> candidates = membershipTable.values().stream()
                .filter(e -> !e.getNode().getNodeId().equals(selfNode.getNodeId()))
                .filter(e
                        -> e.getState() == MembershipState.UP || e.getState() == MembershipState.LOADED_FROM_DB
                || (e.getState() == MembershipState.SUSPECT  && Math.random() < 0.3)
                )
                .collect(Collectors.toList());

        Collections.shuffle(candidates);
        return candidates.stream().limit(GOSSIP_FANOUT).collect(Collectors.toList());
    }
}
