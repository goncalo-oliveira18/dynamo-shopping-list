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
        DotValue<Integer,Integer,ShoppingListItem> deserializedValue = deserializedList.getShoppingListItems().getValues().get("item1");
        ShoppingListItem item = deserializedValue.getValue();
        assertNotNull(item, "Deserialized AWMap should contain key 'item1'");


        assertTrue(item.getTarget().getValue() == 3, "Deserialized item should have target value 3");

        // Step 3: Create another shopping list with same ID but item target 5
        ShoppingList list2 = new ShoppingList("list1", 1);
        ShoppingListItem item2 = new ShoppingListItem(1, ShoppingListItem.ItemType.QUANTITY);
        item2.incrementTarget(5);
        list2.getShoppingListItems().add("item1", item2);

        // Sanity: list2 initially has the item with value 5
        DotValue<Integer,Integer,ShoppingListItem> list2ValuesBefore = list2.getShoppingListItems().getValues().get("item1");
        ShoppingListItem item3 = list2ValuesBefore.getValue();
        assertTrue(item3.getTarget().getValue() == 5);

        // Step 4: Merge deserializedList into list2
        list2.merge(deserializedList);

        DotValue<Integer,Integer,ShoppingListItem> mergedValue = list2.getShoppingListItems().getValues().get("item1");
        assertNotNull(mergedValue);

        assertTrue(mergedValue.getValue().getTarget().getValue() == 8, "Merged set should contain the item with target 5");
    }


}
