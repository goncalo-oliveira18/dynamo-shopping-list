package sdle.shopping_list.CRDT;

public record DotValue<I, E, V>(I id, E event, V value) {

    @Override
    public String toString() {
        return "DottedValue{" +
                "id=" + id +
                ", event=" + event +
                ", value=" + value +
                '}';
    }
}
