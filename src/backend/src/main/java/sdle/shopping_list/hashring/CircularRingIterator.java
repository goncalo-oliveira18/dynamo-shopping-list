package sdle.shopping_list.hashring;

import sdle.shopping_list.nodes.info.HashRingNodeInfo;

import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.TreeMap;


public class CircularRingIterator implements Iterator<HashRingNodeInfo> {

    private Iterator<HashRingNodeInfo> tail;
    private Iterator<HashRingNodeInfo> head;
    private boolean usingTail = true;

    public CircularRingIterator(TreeMap<Integer, HashRingNodeInfo> ring, int startHash) {
        this.tail = ring.tailMap(startHash).values().iterator();
        this.head = ring.headMap(startHash).values().iterator();
    }

    @Override
    public boolean hasNext() {
        return tail.hasNext() || head.hasNext();
    }

    @Override
    public HashRingNodeInfo next() {
        if (usingTail) {
            if (tail.hasNext()) return tail.next();
            usingTail = false;
        }
        if (head.hasNext()) return head.next();
        throw new NoSuchElementException();
    }
}
