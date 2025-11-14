package sdle.shopping_list.CRDT;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Optimized OR-Set using VersionVector for causal tracking.
 * Removes do not need a separate tombstone set; the VersionVector
 * encodes causal history and allows garbage collection.
 */
public class ORSet<V> {
    private Set<DotValue<Integer, Integer, V>> elements;
    private final Dot dot;
    private final int replicaId;

    public ORSet(int replicaId) {
        this.replicaId = replicaId;
        this.elements = new HashSet<>();
        this.dot = new Dot();
    }

    /** Adds a new element with a unique version tag. */
    public synchronized void add(V value) {
        int counter = dot.increment(replicaId);
        elements.add(new DotValue<>(replicaId, counter, value));
    }

    /** Removes all currently known instances of this element. */
    public synchronized void remove(V value) {
        int counter = dot.increment(replicaId);

        // Observed-remove semantics: remove only what’s been seen
        elements = elements.stream()
                .filter(e -> !e.value().equals(value))
                .collect(Collectors.toSet());
    }

    /** Returns all currently visible values. */
    public synchronized Set<V> getValues() {
        return elements.stream()
                .map(DotValue::value)
                .collect(Collectors.toSet());
    }

    /** Merges this ORSet with another replica. */
    public synchronized void merge(ORSet<V> other) {
        Set<DotValue<Integer, Integer, V>> merged = new HashSet<>(this.elements);

        // Include new elements we haven't seen yet
        for (var e : other.elements) {
            if (!this.dot.hasSeen(e.id(), e.event())) {
                merged.add(e);
            }
        }

        this.elements = merged;
        this.dot.merge(other.dot);
    }

    public synchronized Dot getVersionVector() {
        return dot;
    }

    @Override
    public synchronized String toString() {
        return "ORSet{" +
                "replicaId=" + replicaId +
                ", values=" + getValues() +
                ", versionVector=" + dot +
                '}';
    }
}
