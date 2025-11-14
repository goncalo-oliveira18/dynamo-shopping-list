package sdle.shopping_list.CRDT;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ORSetTest {

    @Test
    void testORSetOperations() {
        // Create two ORSet instances
        ORSet<String> orSet1 = new ORSet<>(1); // replica 1
        ORSet<String> orSet2 = new ORSet<>(2); // replica 2

        // Add elements
        orSet1.add("A");
        orSet1.add("B");
        orSet2.add("B");
        orSet2.add("C");

        // Remove elements
        orSet1.remove("A");
        orSet2.remove("B");

        // Assert values before merge
        assertEquals(Set.of("B"), orSet1.getValues(), "ORSet1 values before merge mismatch");
        assertEquals(Set.of("C"), orSet2.getValues(), "ORSet2 values before merge mismatch");

        // Merge sets
        orSet1.merge(orSet2);

        // Assert values after merge
        assertEquals(Set.of("B", "C"), orSet1.getValues(), "ORSet1 values after merge mismatch");
        assertEquals(Set.of("C"), orSet2.getValues(), "ORSet2 values should remain unchanged");
    }
}