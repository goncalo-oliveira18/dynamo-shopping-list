package sdle.shopping_list.gossip;

/**
 * Represents the state of a node in the cluster.
 */
public enum MembershipState {
    UP,        // Node is confirmed alive
    SUSPECT,   // Node is potentially down (loaded from DB or not recently gossiped)
    LEAVING,    // Node is gracefully shutting down
    DOWN        // Node failed and considered down
}