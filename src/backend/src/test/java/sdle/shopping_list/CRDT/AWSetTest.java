package sdle.shopping_list.CRDT;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class AWSetTest {

    @Test
    public void testAddWinsSemantics() {
        // Create two replicas (each with its own replica ID)
        AWSet<String> awSet1 = new AWSet<>(1);
        AWSet<String> awSet2 = new AWSet<>(2);

        // Replica 1 adds X and Y
        awSet1.add("X");
        awSet1.add("Y");

        // Replica 2 adds Y and Z
        awSet2.add("Y");
        awSet2.add("Z");

        // Replica 1 removes X
        awSet1.remove("X");

        // Replica 2 removes Y (its own version)
        awSet2.remove("Y");

        // Before merge assertions
        assertEquals(Set.of("Y"), awSet1.getValues(), "AWSet1 should contain only Y before merge");
        assertEquals(Set.of("Z"), awSet2.getValues(), "AWSet2 should contain only Z before merge");

        // Merge sets (simulating synchronization between replicas)
        awSet1.merge(awSet2);

        // After merge assertions
        assertEquals(Set.of("Y", "Z"), awSet1.getValues(), "AWSet1 should contain Y and Z after merge");
        assertEquals(Set.of("Z"), awSet2.getValues(), "AWSet2 should still contain Z after merge");

        // Merge back to ensure convergence
        awSet2.merge(awSet1);

        // Final convergent state assertions
        assertEquals(Set.of("Y", "Z"), awSet1.getValues(), "AWSet1 should converge to {Y, Z}");
        assertEquals(Set.of("Y", "Z"), awSet2.getValues(), "AWSet2 should converge to {Y, Z}");
    }
}