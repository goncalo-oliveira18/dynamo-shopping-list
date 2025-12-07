package sdle.shopping_list.CRDT;

/**
 * Minimal contract for CRDTs that support in-place merges and
 * require replica ID management.
 *
 * @param <T> concrete CRDT type
 */
public interface Mergeable<T> {
    void merge(T other);
}
