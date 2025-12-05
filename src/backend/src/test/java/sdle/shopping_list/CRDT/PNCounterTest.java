package sdle.shopping_list.CRDT;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PNCounterTest {

    @Test
    void testIncrementDecrement() {
        PNCounter c = new PNCounter(1);

        c.increment();
        c.increment();
        c.decrement();

        assertEquals(1, c.getValue(), "2 increments - 1 decrement = 1");
    }

    @Test
    void testMergeSimple() {
        PNCounter c1 = new PNCounter(1);
        PNCounter c2 = new PNCounter(2);

        c1.increment(); // p1 = {1→2}
        c1.increment();

        c2.increment(); // p2 = {2→1}
        c2.decrement(); // n2 = {2→1}

        c1.merge(c2);

        // After merge:
        // p = {1→2, 2→1} → sum = 3
        // n = {1→0, 2→1} → sum = 1
        // value = 3 - 1 = 2
        assertEquals(2, c1.getValue(), "Merged value should be (2+1) - (0+1) = 2");

        // c2 must remain unchanged
        assertEquals(0, c2.getValue(), "c2 must NOT be modified");
    }

    @Test
    void testMergeBothDirections() {
        PNCounter a = new PNCounter(1);
        PNCounter b = new PNCounter(2);

        a.increment(); // +1
        b.decrement(); // -1

        a.merge(b);
        b.merge(a);

        assertEquals(a.getValue(), b.getValue(), "Merges must converge to same state");
    }

    @Test
    void testCommutativity() {
        PNCounter a = new PNCounter(1);
        PNCounter b = new PNCounter(2);

        a.increment();
        b.decrement();

        PNCounter c1 = new PNCounter(3);
        c1.merge(a);
        c1.merge(b);

        PNCounter c2 = new PNCounter(4);
        c2.merge(b);
        c2.merge(a);

        assertEquals(c1.getValue(), c2.getValue(), "Merge must be commutative");
    }

    @Test
    void testAssociativity() {
        PNCounter a = new PNCounter(1);
        PNCounter b = new PNCounter(2);
        PNCounter c = new PNCounter(3);

        a.increment(); // +1
        b.increment(); // +1
        c.decrement(); // -1

        PNCounter left = new PNCounter(10);
        left.merge(a);
        left.merge(b);
        left.merge(c);

        PNCounter right = new PNCounter(11);
        right.merge(b);
        right.merge(c);
        right.merge(a);

        assertEquals(left.getValue(), right.getValue(), "Merge must be associative");
    }

    @Test
    void testMergeIdempotence() {
        PNCounter c1 = new PNCounter(1);
        PNCounter c2 = new PNCounter(2);

        c1.increment();      // p1 = {1→1}
        c2.increment();      // p2 = {2→1}
        c2.increment();      // p2 = {2→2}

        c1.merge(c2);
        int once = c1.getValue();

        c1.merge(c2);
        int twice = c1.getValue();

        assertEquals(once, twice,
                "Merging twice should have same effect as merging once (idempotence)");
    }

    @Test
    void testMultipleNodesIncrementIndependently() {
        PNCounter c1 = new PNCounter(1);
        PNCounter c2 = new PNCounter(2);
        PNCounter c3 = new PNCounter(3);

        c1.increment();      // +1
        c2.increment();      // +1
        c2.increment();      // +2
        c3.decrement();      // -1

        c1.merge(c2);
        c1.merge(c3);

        assertEquals(1 + 2 - 1, c1.getValue(),
                "Merge must correctly accumulate values from multiple replicas");
    }

    @Test
    void testNegativeResult() {
        PNCounter c = new PNCounter(1);
        c.decrement();
        c.decrement();
        c.increment();

        assertEquals(-1, c.getValue(), "2 dec - 1 inc = -1");
    }

    @Test
    void testMergeDoesNotModifySource() {
        PNCounter a = new PNCounter(1);
        PNCounter b = new PNCounter(2);

        a.increment(); // +1
        b.increment(); // +1
        b.increment(); // +2

        int beforeMerge = b.getValue();

        a.merge(b);

        assertEquals(beforeMerge, b.getValue(), "Source counter must not be modified by merge");
    }

    @Test
    void testToStringDoesNotCrash() {
        PNCounter c = new PNCounter(1);
        c.increment();
        assertDoesNotThrow(c::toString);
    }
}
