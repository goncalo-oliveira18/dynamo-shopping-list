package sdle.shopping_list.CRDT;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;

public class PNCounter<T> implements CRDTSingleMergeable<PNCounter<T>> {

    @JsonProperty("positiveCounter")
    private final GCounter<T> positiveCounter;
    @JsonProperty("negativeCounter")
    private final GCounter<T> negativeCounter;

    /** Constructor used by Jackson to deserialize a PNCounter from its two GCounters. */
    @JsonCreator
    public PNCounter(@JsonProperty("positiveCounter") GCounter<T> positiveCounter,
                     @JsonProperty("negativeCounter") GCounter<T> negativeCounter) {
        // Ensure fields are non-null; if absent, create empty counters with null node id.
        this.positiveCounter = positiveCounter != null ? positiveCounter : new GCounter<>(null);
        this.negativeCounter = negativeCounter != null ? negativeCounter : new GCounter<>(null);
    }

    public PNCounter(T nodeId) {
        this.positiveCounter = new GCounter<T>(nodeId);
        this.negativeCounter = new GCounter<T>(nodeId);
    }

    public void increment() {
        positiveCounter.increment();
    }

    public void increment(int amount) {
        positiveCounter.increment(amount);
    }

    public void decrement() {
        negativeCounter.increment();
    }

    public void decrement(int amount) {
        negativeCounter.increment(amount);
    }


    @JsonIgnore
    public int getValue() {
        return positiveCounter.getValue() - negativeCounter.getValue();
    }

    public GCounter<T> getNegativeCounter() {
        return negativeCounter;
    }

    public GCounter<T> getPositiveCounter() {
        return positiveCounter;
    }


    @Override
    public PNCounter<T> merge(PNCounter<T> other) {
        this.positiveCounter.merge(other.positiveCounter);
        this.negativeCounter.merge(other.negativeCounter);
        return this;
    }

    @Override
    public String toString() {
        return "PNCounter{" +
                "positiveCounter=" + positiveCounter +
                ", negativeCounter=" + negativeCounter +
                ", value=" + getValue() +
                '}';
    }
}