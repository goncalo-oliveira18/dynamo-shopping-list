package sdle.shopping_list.CRDT;

import com.fasterxml.jackson.annotation.JsonProperty;

public record DotValue<I, E, V>(
        @JsonProperty("id") I id,
        @JsonProperty("event") E event,
        @JsonProperty("value") V value
) {

    public V getValue() {
        return value;
    }

    @Override
    public String toString() {
        return "DottedValue{" +
                "id=" + id +
                ", event=" + event +
                ", value=" + value +
                '}';
    }
}
