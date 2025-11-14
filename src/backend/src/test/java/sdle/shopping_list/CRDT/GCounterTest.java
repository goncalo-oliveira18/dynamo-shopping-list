package sdle.shopping_list.CRDT;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GCounterTest {

    @Test
    void testGCounterOperations() {
        // Create two GCounter instances
        GCounter<String> counter1 = new GCounter<>("Node1");
        GCounter<String> counter2 = new GCounter<>("Node2");

        // Increment counters
        counter1.increment();
        counter1.increment();
        counter2.increment();

        // Assert values before merge
        assertEquals(2, counter1.getValue(), "Counter1 value before merge should be 2");
        assertEquals(1, counter2.getValue(), "Counter2 value before merge should be 1");

        // Merge counters
        counter1.merge(counter2);

        // Assert values after merge
        assertEquals(3, counter1.getValue(), "Counter1 value after merge should be 3");
        assertEquals(1, counter2.getValue(), "Counter2 value should remain unchanged");

        // Assert internal state
        assertEquals("GCounter{counters={Node1=2, Node2=1}}", counter1.toString(), "Counter1 internal state mismatch");
        assertEquals("GCounter{counters={Node2=1}}", counter2.toString(), "Counter2 internal state mismatch");
    }
}