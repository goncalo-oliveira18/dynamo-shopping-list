package sdle.shopping_list.CRDT;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class TestShoppingListSerializationAndMerge {
    @Test
    public void testSerializationDeserializationAndMerge() throws Exception {
        // Step 1: Create initial shopping list and add item with target 3
        ShoppingList list1 = new ShoppingList("list1", 0);
        ShoppingListItem item1 = new ShoppingListItem(0, ShoppingListItem.ItemType.QUANTITY);
        item1.incrementTarget(3);
        list1.getShoppingListItems().add("item1", item1);

        // Serialize to JSON
        String json = list1.toJson();

        // Step 2: Deserialize from JSON into new shopping list
        ShoppingList deserializedList = ShoppingList.fromJson(json);
        System.out.println("Deserialized JSON: " + json);

        // After deserialization the AWMap under key "item1" should contain an item
        Set<ShoppingListItem> deserializedValues = deserializedList.getShoppingListItems().get("item1");
        assertNotNull(deserializedValues, "Deserialized AWMap should contain key 'item1'");
        assertFalse(deserializedValues.isEmpty(), "Deserialized values for 'item1' should not be empty");

        // Verify that at least one item has target value 3
        boolean found3 = deserializedValues.stream()
                .anyMatch(it -> it.getTarget().getValue() == 3);
        assertTrue(found3, "Deserialized item should have target value 3");

        // Step 3: Create another shopping list with same ID but item target 5
        ShoppingList list2 = new ShoppingList("list1", 0);
        ShoppingListItem item2 = new ShoppingListItem(0, ShoppingListItem.ItemType.QUANTITY);
        item2.incrementTarget(5);
        list2.getShoppingListItems().add("item1", item2);

        // Sanity: list2 initially has the item with value 5
        Set<ShoppingListItem> list2ValuesBefore = list2.getShoppingListItems().get("item1");
        assertTrue(list2ValuesBefore.stream().anyMatch(it -> it.getTarget().getValue() == 5));

        // Step 4: Merge deserializedList into list2
        list2.merge(deserializedList);

        Set<ShoppingListItem> mergedValues = list2.getShoppingListItems().get("item1");
        assertNotNull(mergedValues);

        boolean has5 = mergedValues.stream().anyMatch(it -> it.getTarget().getValue() == 5);

        assertTrue(has5, "Merged set should contain the item with target 5");
    }

    @Test
    public void testDeserializeJsonFromJavaScript() throws Exception {
        String json = "{\"id\":\"list1\",\"shoppingListItems\":{\"replicaId\":0,\"map\":{\"item1\":{\"replicaId\":0,\"elements\":[{\"id\":0,\"event\":0,\"value\":{\"target\":{\"positiveCounter\":{\"nodeId\":0,\"counters\":{\"0\":3}},\"negativeCounter\":{\"nodeId\":0,\"counters\":{\"0\":0}}},\"acquired\":{\"positiveCounter\":{\"nodeId\":0,\"counters\":{\"0\":0}},\"negativeCounter\":{\"nodeId\":0,\"counters\":{\"0\":0}}},\"checked\":{\"value\":false,\"timestamp\":\"2025-11-28T04:16:43.203Z\"},\"itemType\":\"QUANTITY\"}}],\"dot\":{\"versions\":{\"0\":0}}}}},\"deleted\":{\"value\":false,\"timestamp\":\"2025-11-28T04:16:43.202Z\"}}";

        ShoppingList deserialized = ShoppingList.fromJson(json);
        assertNotNull(deserialized);

        Set<ShoppingListItem> values = deserialized.getShoppingListItems().get("item1");
        assertNotNull(values, "AWMap should expose key 'item1' after deserialization");
        assertFalse(values.isEmpty(), "AWMap 'item1' should not be empty");

        boolean hasTarget3 = values.stream().anyMatch(it -> it.getTarget().getValue() == 3);
        assertTrue(hasTarget3, "Deserialized item should have target value 3 from provided JSON");
    }
}
