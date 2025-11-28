package sdle.shopping_list.CRDT;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;

import java.util.HashMap;
import java.util.Map;

public class GCounter<T> {
    @JsonProperty("nodeId")
    private final T nodeId;
    @JsonProperty("counters")
    private final Map<T, Integer> counters;

    /** Constructor used by Jackson for deserialization. */
    @JsonCreator
    public GCounter(@JsonProperty("nodeId") T nodeId,
                    @JsonProperty("counters") Map<T, Integer> counters) {
        this.nodeId = nodeId;
        if (counters != null) {
            this.counters = new HashMap<>(counters);
        } else {
            this.counters = new HashMap<>();
        }
        // ensure an entry for this node exists
        this.counters.putIfAbsent(nodeId, 0);
    }

    public GCounter(T nodeId) {
        this.nodeId = nodeId;
        this.counters = new HashMap<>();
        this.counters.put(nodeId, 0);
    }

    public void increment() {
        this.counters.put(nodeId, this.counters.get(nodeId) + 1);
    }

    public void increment(int amount) {
        this.counters.put(nodeId, this.counters.get(nodeId) + amount);
    }

    @JsonIgnore
    public int getValue() {
        return this.counters.values().stream().mapToInt(Integer::intValue).sum();
    }

    public T getNodeId() {
        return nodeId;
    }

    public Map<T, Integer> getCounters() {
        return counters;
    }

    public GCounter<T> merge(GCounter<T> other) {
        other.counters.forEach((key, value) ->
                this.counters.put(key, Math.max(this.counters.getOrDefault(key, 0), value))
        );
        return this;
    }

    @Override
    public String toString() {
        return "GCounter{" +
                "counters=" + counters +
                '}';
    }
}