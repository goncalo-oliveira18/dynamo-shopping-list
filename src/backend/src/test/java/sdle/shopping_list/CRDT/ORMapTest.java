package sdle.shopping_list.CRDT;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ORMapTest {

    @Test
    void testORMapOperations() {
        // Create two ORMap instances
        ORMap<String, String> orMap1 = new ORMap<>(1); // replica 1
        ORMap<String, String> orMap2 = new ORMap<>(2); // replica 2

        // Add key-value pairs
        orMap1.add("Key1", "Value1");
        orMap1.add("Key2", "Value2");
        orMap2.add("Key2", "Value3");
        orMap2.add("Key3", "Value4");

        // Remove values
        orMap1.remove("Key1", "Value1");
        orMap2.remove("Key2", "Value3");

        // Assert values before merge
        assertEquals(Map.of("Key2", Set.of("Value2")), orMap1.getEntries(), "ORMap1 values before merge mismatch");
        assertEquals(Map.of("Key3", Set.of("Value4")), orMap2.getEntries(), "ORMap2 values before merge mismatch");

        // Merge maps
        orMap1.merge(orMap2);

        // Assert values after merge
        assertEquals(Map.of("Key2", Set.of("Value2"), "Key3", Set.of("Value4")), orMap1.getEntries(), "ORMap1 values after merge mismatch");
        assertEquals(Map.of("Key3", Set.of("Value4")), orMap2.getEntries(), "ORMap2 values should remain unchanged");
    }
}