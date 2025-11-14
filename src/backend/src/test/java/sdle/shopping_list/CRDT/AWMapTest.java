package sdle.shopping_list.CRDT;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class AWMapTest {

    @Test
    public void testAWMapMerge() {
        // Create two replicas (each with its own replica ID)
        AWMap<String, String> awMap1 = new AWMap<>(1); // replica 1
        AWMap<String, String> awMap2 = new AWMap<>(2); // replica 2

        // Add key-value pairs
        awMap1.add("Key1", "Value1");
        awMap1.add("Key2", "Value2");
        awMap2.add("Key2", "Value3");
        awMap2.add("Key3", "Value4");

        // Remove values
        awMap1.remove("Key1", "Value1");
        awMap2.remove("Key2", "Value3");

        // Before merge assertions
        assertEquals(Map.of("Key2", Set.of("Value2")), awMap1.getAll(), "AWMap1 should contain Key2 -> Value2 before merge");
        assertEquals(Map.of("Key3", Set.of("Value4")), awMap2.getAll(), "AWMap2 should contain Key3 -> Value4 before merge");

        // Merge maps
        awMap1.merge(awMap2);

        // After merge assertions
        assertEquals(Map.of(
                "Key2", Set.of("Value2"),
                "Key3", Set.of("Value4")
        ), awMap1.getAll(), "AWMap1 should contain Key2 -> Value2 and Key3 -> Value4 after merge");

        assertEquals(Map.of("Key3", Set.of("Value4")), awMap2.getAll(), "AWMap2 should remain unchanged after merge");
    }
}