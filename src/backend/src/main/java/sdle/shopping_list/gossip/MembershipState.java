package sdle.shopping_list.gossip;

/**
 * Represents the state of a node in the cluster.
 */
public enum MembershipState {
    UP,            // Node is confirmed alive
    SUSPECT,       // Node is potentially down (not recently gossiped)
    LEAVING,       // Node is gracefully shutting down
    DOWN,          // Node failed and considered down
    LOADED_FROM_DB // Node state loaded from persistent storage
}