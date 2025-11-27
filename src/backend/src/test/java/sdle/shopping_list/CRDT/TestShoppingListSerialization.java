package sdle.shopping_list.CRDT;

import sdle.shopping_list.CRDT.ShoppingList;
import sdle.shopping_list.CRDT.ShoppingListItem;

public class TestShoppingListSerialization {
    public static void main(String[] args) throws Exception {
        // Create new ShoppingList with dummy replicaId 1
        ShoppingList list = new ShoppingList("list1", 0);

        // Add items to shoppingListItems - assuming AWMap has a put method
        ShoppingListItem item1 = new ShoppingListItem(0, ShoppingListItem.ItemType.QUANTITY);
        list.getShoppingListItems().add("item1", item1);

        // Serialize to JSON
        String json = list.toJson();
        System.out.println(json);
    }
}
