package sdle.shopping_list.CRDT;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public class AWMap<K, V extends CRDTSingleMergeable<V>> {

    @JsonProperty("replicaId")
    private int replicaId;

    @JsonProperty("dotContext")
    private Dot dotContext;

    @JsonProperty("keys")
    private AWSet<K> keys;

    @JsonProperty("values")
    private Map<K, DotValue<Integer, Integer, V>> values;

    /** Jackson constructor */
    @JsonCreator
    public AWMap(
            @JsonProperty("replicaId") int replicaId,
            @JsonProperty("dotContext") Dot dotContext,
            @JsonProperty("keys") AWSet<K> keys,
            @JsonProperty("values") Map<K, DotValue<Integer, Integer, V>> values
    ) {
        this.replicaId = replicaId;
        this.dotContext = dotContext != null ? dotContext : new Dot();
        this.keys = keys != null ? keys : new AWSet<>(replicaId);
        this.values = values != null ? new HashMap<>(values) : new HashMap<>();
    }

    public AWMap(int replicaId) {
        this.replicaId = replicaId;
        this.dotContext = new Dot();
        this.keys = new AWSet<>(replicaId);
        this.values = new HashMap<>();
    }

    public synchronized int getReplicaId() {
        return replicaId;
    }

    public synchronized void setReplicaId(int replicaId) {
        this.replicaId = replicaId;
        this.keys.setReplicaId(replicaId);
    }

    public synchronized Dot getDotContext() {
        return new Dot(dotContext.getAll());
    }

    public synchronized void setDotContext(Dot dotContext) {
        this.dotContext = new Dot(dotContext.getAll());
    }

    public synchronized AWSet<K> getKeys() {
        return keys;
    }

    public synchronized void setKeys(AWSet<K> keys) {
        this.keys = keys;
    }

    public synchronized Map<K, DotValue<Integer, Integer, V>> getValues() {
        return new HashMap<>(values);
    }

    public synchronized void setValues(Map<K, DotValue<Integer, Integer, V>> values) {
        this.values = new HashMap<>(values);
    }

    public synchronized DotValue<Integer, Integer, V> getValue(K key) {
        return values.get(key);
    }

    public synchronized Optional<Integer> latestDot(int replica) {
        return dotContext.get(replica);
    }

    public synchronized void add(K key, V value) {
        DotValue<Integer, Integer, V> current = values.get(key);

        if (current == null) {
            int event = dotContext.increment(replicaId);
            values.put(key, new DotValue<>(replicaId, event, value));
            keys.add(key);
        } else {
            current.value().merge(value);
        }
    }

    public synchronized void remove(K key) {
        if (values.remove(key) != null) {
            keys.remove(key);
        }
    }

    public synchronized void merge(AWMap<K, V> other) {
        Set<K> localKeys = new HashSet<>(this.values.keySet());
        Set<K> otherKeys = new HashSet<>(other.values.keySet());

        Set<K> common = new HashSet<>(localKeys);
        common.retainAll(otherKeys);

        for (K key : common) {
            this.values.get(key).value().merge(other.values.get(key).value());
        }

        otherKeys.removeAll(localKeys);
        for (K key : otherKeys) {
            this.values.put(key, other.values.get(key));
        }

        this.keys.merge(other.keys);
        this.dotContext.merge(other.dotContext);
    }

    @JsonIgnore
    public synchronized Map<K, V> getAll() {
        Map<K, V> plain = new HashMap<>();
        values.forEach((key, dottedValue) -> plain.put(key, dottedValue.value()));
        return plain;
    }

    @Override
    public synchronized String toString() {
        return "AWMap{" +
                "replicaId=" + replicaId +
                ", values=" + getAll() +
                '}';
    }
}
