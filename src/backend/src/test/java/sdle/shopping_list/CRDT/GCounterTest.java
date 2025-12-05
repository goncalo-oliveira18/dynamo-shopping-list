package sdle.shopping_list.CRDT;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GCounterTest {

    @Test
    void testIncrement() {
        GCounter counter = new GCounter(1);

        counter.increment();
        counter.increment();
        counter.increment();

        assertEquals(3, counter.getValue(), "Value should be 3 after 3 increments");
        assertEquals(3, counter.getCounters().get(1), "Internal counter for replica 1 should be 3");
    }

    @Test
    void testMergeSimple() {
        GCounter c1 = new GCounter(1);
        GCounter c2 = new GCounter(2);

        c1.increment(); c1.increment();   // 2
        c2.increment();                   // 1

        c1.merge(c2);

        assertEquals(3, c1.getValue(), "Merged total should be 3");
        assertEquals(1, c2.getValue(), "Other counter must remain unchanged");
    }

    @Test
    void testMergeKeepsMaxPerReplica() {
        GCounter a = new GCounter(1);

        // simulate remote state
        Map<Integer, Integer> remoteMap = new HashMap<>();
        remoteMap.put(1, 5);
        GCounter b = new GCounter(1, remoteMap);

        a.increment(); // local = 1

        a.merge(b);

        assertEquals(5, a.getValue(), "Merge must take max(counter[1]) = 5");
    }

    @Test
    void testMergeAddsMissingReplicaEntries() {
        GCounter a = new GCounter(1);
        GCounter b = new GCounter(2);

        b.increment();
        b.increment();

        a.merge(b);

        assertTrue(a.getCounters().containsKey(2), "Merge should introduce new replica entries");
        assertEquals(2, a.getCounters().get(2), "Counter for replica 2 must be copied over");
    }

    @Test
    void testIdempotence() {
        GCounter a = new GCounter(1);
        GCounter b = new GCounter(2);

        a.increment(); // 1
        b.increment(); b.increment(); // 2

        a.merge(b);
        int value1 = a.getValue();

        a.merge(b);
        int value2 = a.getValue();

        assertEquals(value1, value2, "Merge should be idempotent");
    }

    @Test
    void testCommutativity() {
        GCounter a = new GCounter(1);
        GCounter b = new GCounter(2);

        a.increment();             // a1 = 1
        b.increment(); b.increment(); // b2 = 2

        GCounter mergeAB = new GCounter(1);
        mergeAB.getCounters().putAll(a.getCounters());
        mergeAB.merge(b);

        GCounter mergeBA = new GCounter(2);
        mergeBA.getCounters().putAll(b.getCounters());
        mergeBA.merge(a);

        assertEquals(mergeAB.getValue(), mergeBA.getValue(),
                "Merge(a,b) must equal Merge(b,a) (commutative)");
    }

    @Test
    void testAssociativity() {
        GCounter a = new GCounter(1);
        GCounter b = new GCounter(2);
        GCounter c = new GCounter(3);

        a.increment();                 // 1
        b.increment(); b.increment();  // 2
        c.increment(); c.increment(); c.increment(); // 3

        // (a ⊔ b) ⊔ c
        GCounter left = new GCounter(1);
        left.getCounters().putAll(a.getCounters());
        left.merge(b);
        left.merge(c);

        // a ⊔ (b ⊔ c)
        GCounter right = new GCounter(1);
        right.getCounters().putAll(a.getCounters());
        GCounter mid = new GCounter(2);
        mid.getCounters().putAll(b.getCounters());
        mid.merge(c);
        right.merge(mid);

        assertEquals(left.getValue(), right.getValue(),
                "Merge should be associative");
    }

    @Test
    void testIndependentReplicaState() {
        GCounter original = new GCounter(1);

        original.increment();
        original.increment();

        // create manual copy
        GCounter copy = new GCounter(1, original.getCounters());

        // modify copy only
        copy.increment();

        assertEquals(2, original.getValue(), "Original should not change");
        assertEquals(3, copy.getValue(), "Copy should update independently");
    }

    @Test
    void testMergeWithZeroValuesDoesNotOverwriteHigherValues() {
        Map<Integer, Integer> remoteMap = new HashMap<>();
        remoteMap.put(1, 0);
        GCounter remote = new GCounter(1, remoteMap);

        GCounter local = new GCounter(1);
        local.increment(); // 1

        local.merge(remote);

        assertEquals(1, local.getValue(), "Merge must not overwrite higher value with zero");
    }

    @Test
    void testMultipleReplicaMerge() {
        GCounter a = new GCounter(1);
        GCounter b = new GCounter(2);
        GCounter c = new GCounter(3);

        a.increment();                  // 1
        b.increment(); b.increment();   // 2
        c.increment(); c.increment(); c.increment(); // 3

        a.merge(b);
        a.merge(c);

        assertEquals(6, a.getValue(), "Sum of all replicas should be 6");
        assertEquals(3, a.getCounters().size(), "Should contain counters for all replicas");
    }

}
