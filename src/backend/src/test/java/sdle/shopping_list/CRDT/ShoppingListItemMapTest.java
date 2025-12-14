package sdle.shopping_list.CRDT;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ShoppingListItemMapTest {

    @Test
    void testAddAndContainsKey() {
        ShoppingListItemMap<String> map = new ShoppingListItemMap<>(1);
        ShoppingListItem item = new ShoppingListItem(1, ShoppingListItem.ItemType.QUANTITY);

        map.add("apple", item);

        assertTrue(map.getKeys().contains("apple"));
        assertEquals(item, map.getShoppingListItemValue("apple"));
    }

    @Test
    void testRemoveKey() {
        ShoppingListItemMap<String> map = new ShoppingListItemMap<>(1);
        ShoppingListItem item = new ShoppingListItem(1, ShoppingListItem.ItemType.QUANTITY);

        map.add("apple", item);
        map.remove("apple");

        assertFalse(map.getKeys().contains("apple"));
        assertNull(map.getShoppingListItemValue("apple"));
    }

    @Test
    void testRemoveNonExistentKeyDoesNotFail() {
        ShoppingListItemMap<String> map = new ShoppingListItemMap<>(1);
        map.remove("nonexistent");
        // No exception expected
    }

    @Test
    void testMergeDisjointKeys() {
        ShoppingListItemMap<String> map1 = new ShoppingListItemMap<>(1);
        ShoppingListItemMap<String> map2 = new ShoppingListItemMap<>(2);

        ShoppingListItem item1 = new ShoppingListItem(1, ShoppingListItem.ItemType.QUANTITY);
        item1.getTarget().increment();

        ShoppingListItem item2 = new ShoppingListItem(2, ShoppingListItem.ItemType.QUANTITY);
        item2.getTarget().increment();
        item2.getTarget().increment();

        map1.add("apple", item1);
        map2.add("banana", item2);

        map1.merge(map2);

        assertTrue(map1.getKeys().contains("apple"));
        assertTrue(map1.getKeys().contains("banana"));
        assertEquals(1, map1.getShoppingListItemValue("apple").getTarget().getValue());
        assertEquals(2, map1.getShoppingListItemValue("banana").getTarget().getValue());
    }

    @Test
    void testMergeOverlappingKeys() {
        ShoppingListItemMap<String> map1 = new ShoppingListItemMap<>(1);
        ShoppingListItemMap<String> map2 = new ShoppingListItemMap<>(2);

        ShoppingListItem item1a = new ShoppingListItem(1, ShoppingListItem.ItemType.QUANTITY);
        item1a.getTarget().increment(); // 1

        ShoppingListItem item2a = new ShoppingListItem(2, ShoppingListItem.ItemType.QUANTITY);
        item2a.getTarget().increment();
        item2a.getTarget().increment(); // 2

        map1.add("apple", item1a);
        map2.add("apple", item2a);

        map1.merge(map2);

        // After merge, target should reflect merged PNCounters (max per replica)
        int mergedValue = map1.getShoppingListItemValue("apple").getTarget().getValue();
        assertTrue(mergedValue >= 2, "Merged value should be at least 2");
    }

    @Test
    void testMergeRemovesKeysCorrectly_AddWins() {
        ShoppingListItemMap<String> map1 = new ShoppingListItemMap<>(1);
        ShoppingListItemMap<String> map2 = new ShoppingListItemMap<>(2);

        ShoppingListItem item1 = new ShoppingListItem(1, ShoppingListItem.ItemType.QUANTITY);
        ShoppingListItem item2 = new ShoppingListItem(2, ShoppingListItem.ItemType.QUANTITY);

        map1.add("apple", item1);
        map2.add("apple", item2);

        // Both replicas remove "apple"
        map1.remove("apple");
        map2.remove("apple");

        // Now merge
        map1.merge(map2);

        // Now removal is known on both sides, so apple should be removed
        assertFalse(map1.getKeys().contains("apple"));
        assertNull(map1.getShoppingListItemValue("apple"));
    }


    @Test
    void testSettersAndGetters() {
        ShoppingListItemMap<String> map = new ShoppingListItemMap<>(1);
        AWSet<String> newKeys = new AWSet<>(1);
        map.setKeys(newKeys);

        assertEquals(newKeys, map.getKeys());

        ShoppingListItem item = new ShoppingListItem(1, ShoppingListItem.ItemType.CHECKBOX);
        map.setShoppingListItemValues(Map.of("key", item));

        Map<String, ShoppingListItem> values = map.getShoppingListItemValues();
        assertEquals(1, values.size());
        assertEquals(item, values.get("key"));
    }

    @Test
    void testReplicaIdPropagation() {
        ShoppingListItemMap<String> map = new ShoppingListItemMap<>(1);
        assertEquals(1, map.getReplicaId());

        map.setReplicaId(42);
        assertEquals(42, map.getReplicaId());
        assertEquals(42, map.getKeys().getReplicaId());
    }

    @Test
    void testToStringNotEmpty() {
        ShoppingListItemMap<String> map = new ShoppingListItemMap<>(1);
        String str = map.toString();
        assertNotNull(str);
        assertTrue(str.contains("replicaId"));
    }

    @Test
    void testMergeCreatesLocalReplicaItemsWhenMissing() {
        ShoppingListItemMap<String> local = new ShoppingListItemMap<>(1);
        ShoppingListItemMap<String> remote = new ShoppingListItemMap<>(2);
        ShoppingListItem item = new ShoppingListItem(2, ShoppingListItem.ItemType.QUANTITY);
        item.getTarget().increment();
        item.getAcquired().increment();

        remote.add("apple", item);

        local.merge(remote);

        ShoppingListItem merged = local.getShoppingListItemValue("apple");
        assertNotNull(merged, "Merged item should exist locally");
        assertEquals(1, merged.getReplicaId(), "Merged instance should adopt local replicaId");
        assertEquals(1, merged.getTarget().getValue(), "Counters must be merged into new instance");
        assertEquals(1, merged.getAcquired().getValue());
    }
}
