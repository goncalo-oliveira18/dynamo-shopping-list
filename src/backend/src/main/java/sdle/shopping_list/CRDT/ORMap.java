package sdle.shopping_list.CRDT;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Optimized OR-Map (Observed-Remove Map) built on top of ORSet.
 *
 * Each key maps to an ORSet of values. The VersionVector ensures
 * causal consistency and supports tombstone-free garbage collection.
 */
public class ORMap<K, V> {
    private final Map<K, ORSet<V>> map;
    private final int replicaId;

    public ORMap(int replicaId) {
        this.map = new HashMap<>();
        this.replicaId = replicaId;
    }

    /** Adds a value to the ORSet under the given key. */
    public synchronized void add(K key, V value) {
        map.computeIfAbsent(key, k -> new ORSet<>(replicaId)).add(value);
    }

    /** Removes a specific value from the ORSet under the given key. */
    public synchronized void remove(K key, V value) {
        if (map.containsKey(key)) {
            map.get(key).remove(value);
        }
    }

    /** Removes an entire key and its associated ORSet. */
    public synchronized void removeKey(K key) {
        map.remove(key);
    }

    /** Returns a snapshot of all keys and their visible values. */
    public synchronized Map<K, Set<V>> getEntries() {
        Map<K, Set<V>> result = new HashMap<>();
        for (Map.Entry<K, ORSet<V>> entry : map.entrySet()) {
            Set<V> values = entry.getValue().getValues();
            if (!values.isEmpty()) {
                result.put(entry.getKey(), values);
            }
        }
        return result;
    }

    /** Merges this ORMap with another replica’s ORMap. */
    public synchronized void merge(ORMap<K, V> other) {
        other.map.forEach((key, otherSet) ->
                this.map.computeIfAbsent(key, k -> new ORSet<>(replicaId))
                        .merge(otherSet)
        );
    }

    @Override
    public synchronized String toString() {
        return "ORMap{" +
                "replicaId=" + replicaId +
                ", entries=" + getEntries() +
                '}';
    }
}
