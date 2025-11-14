package sdle.shopping_list.CRDT;

import java.time.Instant;

public class LWWRegister<T> {
    private T value;
    private Instant timestamp;

    public LWWRegister(T initialValue) {
        this.value = initialValue;
        this.timestamp = Instant.now();
    }

    public synchronized void set(T newValue) {
        Instant now = Instant.now();
        if (now.isAfter(this.timestamp)) {
            this.value = newValue;
            this.timestamp = now;
        }
    }

    public synchronized T getValue() {
        return this.value;
    }

    public synchronized void merge(LWWRegister<T> other) {
        if (other.timestamp.isAfter(this.timestamp)) {
            this.value = other.value;
            this.timestamp = other.timestamp;
        }
    }

    @Override
    public String toString() {
        return "LWWRegister{" +
                "value=" + value +
                ", timestamp=" + timestamp +
                '}';
    }
}