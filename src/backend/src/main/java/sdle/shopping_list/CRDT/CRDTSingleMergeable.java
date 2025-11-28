package sdle.shopping_list.CRDT;

/**
 * Minimal contract for CRDT payloads that support in-place merges.
 * @param <T> concrete CRDT type
 */
public interface CRDTSingleMergeable<T> {
    void merge(T other);
}
