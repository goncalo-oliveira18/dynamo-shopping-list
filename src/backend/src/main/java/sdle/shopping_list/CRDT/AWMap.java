package sdle.shopping_list.CRDT;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public class AWMap<K, V> {
    @JsonProperty("map")
    private Map<K, AWSet<V>> map;
    @JsonProperty("replicaId")
    private int replicaId;

    /** Jackson constructor */
    @JsonCreator
    public AWMap(@JsonProperty("replicaId") int replicaId,
                 @JsonProperty("map") Map<K, AWSet<V>> map) {
        this.replicaId = replicaId;
        this.map = map != null ? new HashMap<>(map) : new HashMap<>();
    }

    public AWMap(int replicaId) {
        this.replicaId = replicaId;
        this.map = new HashMap<>();
    }

    public Map<K, AWSet<V>> getMap()
    {
        return map;
    }

    public int getReplicaId()
    {
        return replicaId;
    }
    // Adds a key-value pair to the map.
    public synchronized void add(K key, V value) {
        map.computeIfAbsent(key, k -> new AWSet<>(replicaId)).add(value);
    }

    // Removes a specific value for a given key.
    public synchronized void remove(K key, V value) {
        AWSet<V> awSet = map.get(key);
        if (awSet != null) {
            awSet.remove(value);
            if (awSet.getValues().isEmpty()) {
                map.remove(key); // Remove the key if its set becomes empty.
            }
        }
    }

    // Retrieves the current set of values for a given key.
    public synchronized Set<V> get(K key) {
        AWSet<V> awSet = map.get(key);
        return awSet != null ? awSet.getValues() : Set.of();
    }

    // Retrieves all key-value pairs in the map.
    @JsonIgnore
    public synchronized Map<K, Set<V>> getAll() {
        return map.entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        entry -> entry.getValue().getValues()
                ));
    }

    // Merges the current map with another AWMap, ensuring causal consistency.
    public synchronized void merge(AWMap<K, V> other) {
        for (Map.Entry<K, AWSet<V>> entry : other.map.entrySet()) {
            K key = entry.getKey();
            AWSet<V> otherSet = entry.getValue();

            map.merge(key, otherSet, (thisSet, thatSet) -> {
                thisSet.merge(thatSet);
                return thisSet;
            });
        }
    }

    @Override
    public synchronized String toString() {
        return "AWMap{" +
                "replicaId=" + replicaId +
                ", map=" + getAll() +
                '}';
    }
}