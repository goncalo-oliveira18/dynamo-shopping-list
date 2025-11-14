package sdle.shopping_list.CRDT;

public class PNCounter<T> {
    private final GCounter<T> positiveCounter;
    private final GCounter<T> negativeCounter;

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

    public int getValue() {
        return positiveCounter.getValue() - negativeCounter.getValue();
    }

    public void merge(PNCounter<T> other) {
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