package sdle.shopping_list.CRDT;

import com.fasterxml.jackson.annotation.JsonProperty;

public class ElementDotPair<V> {

    @JsonProperty("element")
    public final V element;

    @JsonProperty("dot")
    public final Dot dot;

    public ElementDotPair(@JsonProperty("element") V element,@JsonProperty("dot") Dot dot) {
        this.element = element;
        this.dot = dot;
    }

    public V getElement() {
        return element;
    }

    public Dot getDot() {
        return dot;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ElementDotPair<?> that)) return false;
        if (element != null ? !element.equals(that.element) : that.element != null) return false;
        return dot != null ? dot.equals(that.dot) : that.dot == null;
    }

    @Override
    public int hashCode() {
        int result = element != null ? element.hashCode() : 0;
        result = 31 * result + (dot != null ? dot.hashCode() : 0);
        return result;
    }
}
