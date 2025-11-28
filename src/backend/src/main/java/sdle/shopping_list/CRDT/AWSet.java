package sdle.shopping_list.CRDT;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

public class AWSet<V> {
    private Set<DotValue<Integer, Integer, V>> elements;
    private Dot dot;
    private int replicaId;

    public AWSet(int replicaId) {
        this.replicaId = replicaId;
        this.elements = new HashSet<>();
        this.dot = new Dot();
    }

    // Adds a value to the set, associating it with the current replica's next event counter.
    public synchronized void add(V value) {
        int counter = dot.increment(replicaId);
        elements.add(new DotValue<>(replicaId, counter, value));
    }

    // Removes all occurrences of the specified value from the set.
    public synchronized void remove(V value) {
        elements = elements.stream()
                .filter(e -> !e.value().equals(value))
                .collect(Collectors.toSet());
    }

    // Retrieves the current set of values, excluding metadata.
    public synchronized Set<V> getValues() {
        return elements.stream()
                .map(DotValue::value)
                .collect(Collectors.toSet());
    }

    // Merges the current set with another AWSet, ensuring causal consistency.
    public synchronized void merge(AWSet<V> other) {
        Set<DotValue<Integer, Integer, V>> merged = new HashSet<>(this.elements);

        // Add elements from the other set that this replica has not seen.
        for (DotValue<Integer, Integer, V> e : other.elements) {
            if (!this.dot.hasSeen(e.id(), e.event())) {
                merged.add(e);
            }
        }

        // Retain elements that the other replica has not seen.
        for (DotValue<Integer, Integer, V> e : this.elements) {
            if (!other.dot.hasSeen(e.id(), e.event())) {
                merged.add(e);
            }
        }

        this.elements = merged;
        this.dot.merge(other.dot);
    }

    // Returns the version vector associated with this set.
    public synchronized Dot getVersionVector() {
        return dot;
    }

    // Returns the replica ID of this set.
    public synchronized int getReplicaId() {
        return replicaId;
    }

    public synchronized void setReplicaId(int replicaId) {
        this.replicaId = replicaId;
    }

    @Override
    public synchronized String toString() {
        return "AWSet{" +
                "replicaId=" + replicaId +
                ", elements=" + getValues() +
                ", versionVector=" + dot +
                '}';
    }
}