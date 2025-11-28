package sdle.shopping_list.CRDT;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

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
    @JsonProperty("map")
    private final Map<K, ORSet<V>> map;
    @JsonProperty("replicaId")
    private final int replicaId;

    /** Jackson constructor */
    @JsonCreator
    public ORMap(@JsonProperty("replicaId") int replicaId,
                 @JsonProperty("map") Map<K, ORSet<V>> map) {
        this.replicaId = replicaId;
        this.map = map != null ? new HashMap<>(map) : new HashMap<>();
    }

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

    public synchronized Map<K, ORSet<V>> getMap()
    {
        return map;
    }

    public synchronized int getReplicaId()
    {
        return replicaId;
    }

    /** Returns a snapshot of all keys and their visible values. */
    @JsonIgnore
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
    public synchronized ORMap<K,V> merge(ORMap<K, V> other) {
        other.map.forEach((key, otherSet) ->
                this.map.computeIfAbsent(key, k -> new ORSet<>(replicaId))
                        .merge(otherSet)
        );
        return this;
    }

    @Override
    public synchronized String toString() {
        return "ORMap{" +
                "replicaId=" + replicaId +
                ", entries=" + getEntries() +
                '}';
    }
}
