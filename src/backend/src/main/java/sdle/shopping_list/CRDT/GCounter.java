package sdle.shopping_list.CRDT;

import java.util.HashMap;
import java.util.Map;

public class GCounter<T> {
    private final T nodeId;
    private final Map<T, Integer> counters;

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

    public int getValue() {
        return this.counters.values().stream().mapToInt(Integer::intValue).sum();
    }

    public void merge(GCounter<T> other) {
        other.counters.forEach((key, value) ->
                this.counters.put(key, Math.max(this.counters.getOrDefault(key, 0), value))
        );
    }

    @Override
    public String toString() {
        return "GCounter{" +
                "counters=" + counters +
                '}';
    }
}