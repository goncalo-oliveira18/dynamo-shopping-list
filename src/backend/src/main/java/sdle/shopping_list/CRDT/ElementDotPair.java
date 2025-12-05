package sdle.shopping_list.CRDT;

public class ElementDotPair<V> {
    public V getElement() {
        return element;
    }

    public Dot<Integer> getDot() {
        return dot;
    }

    public final V element;
    public final Dot<Integer> dot;

    public ElementDotPair(V element, Dot<Integer> dot) {
        this.element = element;
        this.dot = dot;
    }
}
