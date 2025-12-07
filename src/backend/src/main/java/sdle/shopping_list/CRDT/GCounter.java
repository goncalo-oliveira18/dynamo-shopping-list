package sdle.shopping_list.CRDT;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;

import java.util.HashMap;
import java.util.Map;

//State-based G-Counter CRDT

public class GCounter {

    // node id is the unique identifier for this replica/node (i in CRDT semantics)
    @JsonProperty("replicaId")
    private final Integer replicaId;
    @JsonProperty("counters")
    private final Map<Integer, Integer> counters;

    /** Constructor used by Jackson for deserialization. */
    @JsonCreator
    public GCounter(@JsonProperty("replicaId") Integer replicaId,
                    @JsonProperty("counters") Map<Integer, Integer> counters) {
        this.replicaId = replicaId;
        if (counters != null) {
            this.counters = new HashMap<>(counters);
        } else {
            this.counters = new HashMap<>();
        }
        // ensure an entry for this node exists
        this.counters.putIfAbsent(replicaId, 0);
    }

    public GCounter(Integer replicaId) {
        this.replicaId = replicaId;
        this.counters = new HashMap<>();
        this.counters.put(replicaId, 0);
    }

    // increment i = m{i -> m{i} + 1}
    // Basically means increment the counter for this node
    public void increment() {
        this.counters.put(replicaId, this.counters.get(replicaId) + 1);
    }

    /***
     * Likely not needed and not listed in slides but could be useful
    public void increment(int amount) {
        this.counters.put(replicaId, this.counters.get(replicaId) + amount);
    }
     ***/

    // value(m) = sum over all  m{j} such that j in dom(m)
    // Basically means sum the counters of all nodes
    @JsonIgnore
    public Integer getValue() {
        return this.counters.values().stream().mapToInt(Integer::intValue).sum();
    }

    // Just return replicaId (i in CRDInteger semantics)
    public Integer getReplicaId() {
        return replicaId;
    }

    public Map<Integer, Integer> getCounters() {
        return counters;
    }

    // merge(m, m') = { j -> max(m{j}, m'{j}) | j in dom(m) union dom(m') }
    // Basically means for each node, take the maximum counter value between the two replicas
    public void merge(GCounter other) {
        // for each entry in the other you see if it exists in this, if it does take the max else add it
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