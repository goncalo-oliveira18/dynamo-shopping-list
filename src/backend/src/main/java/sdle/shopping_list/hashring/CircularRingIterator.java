package sdle.shopping_list.hashring;

import sdle.shopping_list.hashring.HashRingNode;

import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.TreeMap;


public class CircularRingIterator implements Iterator<HashRingNode> {

    private Iterator<HashRingNode> tail;
    private Iterator<HashRingNode> head;
    private boolean usingTail = true;

    public CircularRingIterator(TreeMap<Integer, HashRingNode> ring, int startHash) {
        this.tail = ring.tailMap(startHash).values().iterator();
        this.head = ring.headMap(startHash).values().iterator();
    }

    @Override
    public boolean hasNext() {
        return tail.hasNext() || head.hasNext();
    }

    @Override
    public HashRingNode next() {
        if (usingTail) {
            if (tail.hasNext()) return tail.next();
            usingTail = false;
        }
        if (head.hasNext()) return head.next();
        throw new NoSuchElementException();
    }
}
