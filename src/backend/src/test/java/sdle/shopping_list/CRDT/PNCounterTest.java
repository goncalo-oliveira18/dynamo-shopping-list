package sdle.shopping_list.CRDT;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PNCounterTest {

    @Test
    void testPNCounterOperations() {
        // Create two PNCounter instances
        PNCounter<String> pnCounter1 = new PNCounter<>("Node1");
        PNCounter<String> pnCounter2 = new PNCounter<>("Node2");

        // Perform operations on pnCounter1
        pnCounter1.increment();
        pnCounter1.increment();
        pnCounter1.decrement();

        // Perform operations on pnCounter2
        pnCounter2.increment();
        pnCounter2.decrement();
        pnCounter2.decrement();

        // Assert values before merge
        assertEquals(1, pnCounter1.getValue(), "PNCounter1 value before merge should be 1");
        assertEquals(-1, pnCounter2.getValue(), "PNCounter2 value before merge should be -1");

        // Merge counters
        pnCounter1.merge(pnCounter2);

        // Assert values after merge
        assertEquals(0, pnCounter1.getValue(), "PNCounter1 value after merge should be 0");
        assertEquals(-1, pnCounter2.getValue(), "PNCounter2 value should remain unchanged");

        // Assert internal state
        assertEquals("PNCounter{positiveCounter=GCounter{counters={Node1=2, Node2=1}}, negativeCounter=GCounter{counters={Node1=1, Node2=2}}, value=0}",
                pnCounter1.toString(), "PNCounter1 internal state mismatch");
        assertEquals("PNCounter{positiveCounter=GCounter{counters={Node2=1}}, negativeCounter=GCounter{counters={Node2=2}}, value=-1}",
                pnCounter2.toString(), "PNCounter2 internal state mismatch");
    }
}