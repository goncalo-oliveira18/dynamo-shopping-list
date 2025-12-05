package sdle.shopping_list.CRDT;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;

// PNCounter class basically a combination of two G-Counters: one for increments (p) and another for decrements (n).
// The value of the PNCounter is calculated as the difference between the two G-Counters
public class PNCounter implements Mergeable<PNCounter> {

    @JsonProperty("replicaId")
    private final Integer replicaId;

    @JsonProperty("positiveCounter")
    private final GCounter positiveCounter;

    @JsonProperty("negativeCounter")
    private final GCounter negativeCounter;

    /** Constructor used by Jackson to deserialize a PNCounter from its two GCounters. */
    @JsonCreator
    public PNCounter(@JsonProperty("replicaId") Integer replicaId,
                     @JsonProperty("positiveCounter") GCounter positiveCounter,
                     @JsonProperty("negativeCounter") GCounter negativeCounter){
        this.replicaId = replicaId != null ? replicaId : 0;
        this.positiveCounter = positiveCounter != null ? positiveCounter : new GCounter(this.replicaId);
        this.negativeCounter = negativeCounter != null ? negativeCounter : new GCounter(this.replicaId);
    }

    public PNCounter(Integer replicaId){
        // Ensure fields are non-null; if absent, create empty counters with null node id.
        //constructor code kinda weird but ok xd (i did this to avoid jackson issues)
        this.replicaId = replicaId;
        this.positiveCounter = new GCounter(replicaId);
        this.negativeCounter = new GCounter(replicaId);
    }


    // inci ((p, n)) = (inci (p), n)
    public void increment() {
        positiveCounter.increment();
    }

    /** Likely not needed and not listed in slides but could be useful
     * public void increment(int amount) {
        positiveCounter.increment(amount);
    }**/

    // deci ((p, n)) = (p, inci (n))
    public void decrement() {
        negativeCounter.increment();
    }

    /** Likely not needed and not listed in slides but could be useful
    public void decrement(int amount) {
        negativeCounter.increment(amount);
    }*/


    // value((p, n)) = value(p) − value(n)
    @JsonIgnore
    public Integer getValue() {
        return positiveCounter.getValue() - negativeCounter.getValue();
    }

    public GCounter getNegativeCounter() {
        return negativeCounter;
    }

    public GCounter getPositiveCounter() {
        return positiveCounter;
    }

    public Integer getReplicaId() {
        return replicaId;
    }

    // merge((p1, n1), (p2, n2)) = (merge(p1, p2), merge(n1, n2))
    @Override
    public void merge(PNCounter other) {
        this.positiveCounter.merge(other.positiveCounter);
        this.negativeCounter.merge(other.negativeCounter);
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