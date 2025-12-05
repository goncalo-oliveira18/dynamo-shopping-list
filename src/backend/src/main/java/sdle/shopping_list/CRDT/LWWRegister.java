package sdle.shopping_list.CRDT;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;

import java.time.Instant;

public class LWWRegister<T> {

    @JsonProperty("value")
    private T value;

    @JsonProperty("timestamp")
    private Instant timestamp;

    /** Jackson constructor */
    @JsonCreator
    public LWWRegister(@JsonProperty("value") T value,
                       @JsonProperty("timestamp") Instant timestamp) {
        this.value = value;
        this.timestamp = timestamp != null ? timestamp : Instant.now();
    }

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

    @JsonIgnore
    public synchronized T getValue() {
        return this.value;
    }

    public synchronized Instant getTimestamp() {
        return this.timestamp;
    }

    public synchronized LWWRegister<T> merge(LWWRegister<T> other) {
        if (other.timestamp.isAfter(this.timestamp)) {
            this.value = other.value;
            this.timestamp = other.timestamp;
        }
        return this;
    }

    @Override
    public String toString() {
        return "LWWRegister{" +
                "value=" + value +
                ", timestamp=" + timestamp +
                '}';
    }
}