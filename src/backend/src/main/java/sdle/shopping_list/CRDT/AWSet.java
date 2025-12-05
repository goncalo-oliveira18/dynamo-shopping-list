package sdle.shopping_list.CRDT;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

// AWSet〈E 〉 = P(E × I × N) × P(I × N)
// You have s that has the set of elements with their dots and the causal context
// and you have the causal context cc that has the dots that have been added (yes added xd  I was a bit confused myself)
public class AWSet<V> implements Mergeable<AWSet<V>> {

    @JsonProperty("set")
    private Set<ElementDotPair<V>> set;

    @JsonProperty("causalContext")
    private Set<Dot<Integer>> causalContext;

    @JsonProperty("nodeId")
    private int replicaId;

    /** Jackson constructor */
    @JsonCreator
    public AWSet(@JsonProperty("replicaId") int replicaId,
                 @JsonProperty("set") Set<ElementDotPair<V>> set,
                 @JsonProperty("causalContext") Set<Dot<Integer>> causalContext) {
        this.replicaId = replicaId;
        this.set = set != null ? new HashSet<>(set) : new HashSet<>();
        this.causalContext = causalContext != null ? new HashSet<>(causalContext) : new HashSet<>();
    }
    public AWSet(@JsonProperty("replicaId") int replicaId
) {
        this.replicaId = replicaId;
        this.set = new HashSet<>();
        this.causalContext = new HashSet<>();
    }

    // Adds a value to the set, associating it with the current replica's next event counter.
    // maxi (c) = max({n | (i, n) ∈ c} ∪ {0})
    public int getMaxSeqForReplica(Set<Dot<Integer>> causalContext, Integer replicaId) {
        return causalContext.stream()
                .filter(dot -> dot.getReplicaId().equals(replicaId))
                .mapToInt(Dot::getSeq)
                .max()
                .orElse(0);
    }

    // addi (e, (s, c)) = (s ∪ {(e, d)}, c ∪ {d}) where d = nexti (c)
    // where nexti (c) = (i, maxi (c) + 1)
    // long story short we add element with dot to the set and we add the dot to the causal context
    public synchronized void add(V value) {
        int nextSeq = getMaxSeqForReplica(causalContext, replicaId) + 1;
        Dot<Integer> d = new Dot<>(replicaId, nextSeq);
        ElementDotPair<V> newElement = new ElementDotPair<>(value, d);
        set.add(newElement);
        causalContext.add(d);
    }

    // rmvi (e, (s, c)) = (s \ {(e, d) | (e, d) ∈ s}, c)
    // Basically we remove element from the set regardless of its dot and keep the causal context unchanged
    public synchronized void remove(V value) {
        set.removeIf(elementDotPair -> elementDotPair.getElement().equals(value));
    }

    // elements((s, c)) = {e | (e, d) ∈ s}
    public synchronized Set<V> getElements() {
        return set.stream()
                .map(ElementDotPair::getElement)
                .collect(Collectors.toSet());
    }

    // contains(e, (s, c)) = e ∈ elements((s, c))
    public Boolean contains (V value) {
        return getElements().contains(value);
    }


    // The logic is quite complex so bear with me
    // (s, c) t (s′, c′) = (s ∩ s′ ∪ f (s, c′) ∪ f (s′, c), c ∪ c′)
    //where f (a, b) = {(e, d) | (e, d) ∈ a ∧ d 6 ∈ b}
    // For the set related part we get the elements in both sets (s ∩ s′)
    // then we get the elements in this set that the other replica has not seen (f (s, c′))
    // and finally we get the elements in the other set that this replica has not seen (f (s′, c))
    // For the causal context we just merge them (c ∪ c′)

    public synchronized void merge(AWSet<V> other) {
        Set<ElementDotPair<V>> otherSet = other.set;
        Set<Dot<Integer>> otherCausalContext = other.causalContext;
        Set<ElementDotPair<V>> mergedSet = new HashSet<>();

        // Add elements present in both sets.
        for (ElementDotPair<V> e : this.set) {
            if (otherSet.contains(e)) {
                mergedSet.add(e);
            }
        }

        // add elements from this set that the other replica has not seen.
        for (ElementDotPair<V> e : this.set) {
            if (otherCausalContext.stream().noneMatch(dot -> dot.equals(e.getDot())))
            {
                mergedSet.add(e);
            }
        }

        // add elements from the other set that this replica has not seen.
        for (ElementDotPair<V> e : otherSet) {
            if (this.causalContext.stream().noneMatch(dot -> dot.equals(e.getDot())))
            {
                mergedSet.add(e);
            }
        }
        this.set = mergedSet;
        // Merge causal contexts.
        this.causalContext.addAll(otherCausalContext);

    }

    // Returns the replica ID of this set.
    public synchronized int getReplicaId() {
        return replicaId;
    }

    public synchronized void setReplicaId(int replicaId) {
        this.replicaId = replicaId;
    }

    public Set<Dot<Integer>> getCausalContext() {
        return causalContext;
    }

    public Set<ElementDotPair<V>> getSet() {
        return set;
    }

    @Override
    public synchronized String toString() {
        return "AWSet{" +
                "replicaId=" + replicaId +
                ", elements=" + getElements() +
                ", causalContext=" + causalContext +
                '}';
    }
}