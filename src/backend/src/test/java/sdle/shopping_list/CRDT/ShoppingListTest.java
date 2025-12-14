package sdle.shopping_list.CRDT;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShoppingListTest {


    private ShoppingListItemMap<String> list1;
    private ShoppingListItemMap<String> list2;

    @BeforeEach
    void setUp() {
        list1 = new ShoppingListItemMap<>(1);
        list2 = new ShoppingListItemMap<>(2);
    }

    @Test
    void testSerializeToJson() throws Exception {
        ShoppingListItem item = new ShoppingListItem(1);
        item.getTarget().increment();
        list1.add("apples", item);

        ShoppingList list = new ShoppingList("list1", list1, false, 1);
        String json = list.toJson();
        assertNotNull(json);
        assertTrue(json.contains("apples"));
    }

    @Test
    void testDeserializeFromJson() throws Exception {
        ShoppingListItem item = new ShoppingListItem(1);
        item.getTarget().increment();
        list1.add("milk", item);

        ShoppingList list = new ShoppingList("list1", list1, false, 1);
        String json = list.toJson();
        ShoppingList restored = ShoppingList.fromJson(json);

        assertEquals(list.getId(), restored.getId());
        assertTrue(restored.getShoppingListItems().getKeys().contains("milk"));
    }

    @Test
    void testSerializeMergeDeserialize() throws Exception {
        ShoppingListItem item1 = new ShoppingListItem(1);
        item1.getTarget().increment();
        list1.add("apples", item1);
        ShoppingList list1Obj = new ShoppingList("list1", list1, false, 1);
        String json1 = list1Obj.toJson();

        ShoppingListItem item2 = new ShoppingListItem(2);
        item2.getTarget().increment();
        list2.add("bananas", item2);
        ShoppingList list2Obj = new ShoppingList("list1", list2, false, 2);

        ShoppingList deserialized = ShoppingList.fromJson(json1);
        list2Obj.merge(deserialized);

        assertTrue(list2Obj.getShoppingListItems().getKeys().contains("apples"));
        assertTrue(list2Obj.getShoppingListItems().getKeys().contains("bananas"));
    }

    @Test
    void testMergeEmptyLists() {
        ShoppingList list1Obj = new ShoppingList("list1", 1);
        ShoppingList list2Obj = new ShoppingList("list1", 2);

        list1Obj.merge(list2Obj);

        assertEquals(0, list1Obj.getShoppingListItems().getKeys().getSet().size());
    }

    @Test
    void testMergeWithDeletedFlag() {
        ShoppingListItem item = new ShoppingListItem(1);
        item.getTarget().increment();
        list1.add("apples", item);
        ShoppingList list1Obj = new ShoppingList("list1", list1, false, 1);

        // create a replica that is marked deleted
        ShoppingList list2Obj = new ShoppingList("list1", list2, true, 2);

        list1Obj.merge(list2Obj);

        assertTrue(list1Obj.getDeleted());
    }

    @Test
    void testMergeConcurrentAdds() {
        ShoppingListItem item1 = new ShoppingListItem(1);
        item1.getTarget().increment();
        list1.add("apples", item1);
        ShoppingList list1Obj = new ShoppingList("list1", list1, false, 1);

        ShoppingListItem item2 = new ShoppingListItem(2);
        item2.getTarget().increment();
        list2.add("bananas", item2);
        ShoppingList list2Obj = new ShoppingList("list1", list2, false, 2);

        list1Obj.merge(list2Obj);

        assertEquals(2, list1Obj.getShoppingListItems().getKeys().getSet().size());
        assertTrue(list1Obj.getShoppingListItems().getKeys().contains("apples"));
        assertTrue(list1Obj.getShoppingListItems().getKeys().contains("bananas"));
    }

    @Test
    void testMergeSameItemDifferentQuantities() {
        ShoppingListItem item1 = new ShoppingListItem(1);
        item1.getTarget().increment();
        item1.getTarget().increment();
        list1.add("apples", item1);
        ShoppingList list1Obj = new ShoppingList("list1", list1, false, 1);

        ShoppingListItem item2 = new ShoppingListItem(2);
        item2.getTarget().increment();
        list2.add("apples", item2);
        ShoppingList list2Obj = new ShoppingList("list1", list2, false, 2);

        list1Obj.merge(list2Obj);

        assertNotNull(list1Obj.getShoppingListItems().getShoppingListItemValue("apples"));
    }

    @Test
    void testMergeMultipleRounds() {
        ShoppingList list1Obj = new ShoppingList("list1", 1);
        ShoppingList list2Obj = new ShoppingList("list1", 2);
        ShoppingList list3Obj = new ShoppingList("list1", 3);

        ShoppingListItem item1 = new ShoppingListItem(1);
        item1.getTarget().increment();
        list1Obj.getShoppingListItems().add("apples", item1);

        ShoppingListItem item2 = new ShoppingListItem(2);
        item2.getTarget().increment();
        list2Obj.getShoppingListItems().add("bananas", item2);

        ShoppingListItem item3 = new ShoppingListItem(3);
        item3.getTarget().increment();
        list3Obj.getShoppingListItems().add("cherries", item3);

        list1Obj.merge(list2Obj);
        list1Obj.merge(list3Obj);

        assertEquals(3, list1Obj.getShoppingListItems().getKeys().getSet().size());
        assertTrue(list1Obj.getShoppingListItems().getKeys().contains("apples"));
        assertTrue(list1Obj.getShoppingListItems().getKeys().contains("bananas"));
        assertTrue(list1Obj.getShoppingListItems().getKeys().contains("cherries"));
    }

    @Test
    void testMergeWithJsonRoundTrip() throws Exception {
        ShoppingListItem item1 = new ShoppingListItem(1);
        item1.getTarget().increment();
        list1.add("apples", item1);
        ShoppingList list1Obj = new ShoppingList("list1", list1, false, 1);
        String json1 = list1Obj.toJson();

        ShoppingListItem item2 = new ShoppingListItem(2);
        item2.getTarget().increment();
        list2.add("bananas", item2);
        ShoppingList list2Obj = new ShoppingList("list1", list2, false, 2);

        ShoppingList deserialized = ShoppingList.fromJson(json1);
        list2Obj.merge(deserialized);
        String json2 = list2Obj.toJson();

        ShoppingList final_list = ShoppingList.fromJson(json2);
        assertEquals(2, final_list.getShoppingListItems().getKeys().getSet().size());
        assertTrue(final_list.getShoppingListItems().getKeys().contains("apples"));
        assertTrue(final_list.getShoppingListItems().getKeys().contains("bananas"));
    }

    @Test
    void testMergeIdempotency() throws Exception {
        ShoppingListItem item = new ShoppingListItem(1);
        item.getTarget().increment();
        list1.add("apples", item);
        ShoppingList list1Obj = new ShoppingList("list1", list1, false, 1);

        ShoppingList list2Obj = new ShoppingList("list1", 2);

        list1Obj.merge(list2Obj);
        String json1 = list1Obj.toJson();

        list1Obj.merge(list2Obj);
        String json2 = list1Obj.toJson();

        assertEquals(json1, json2);
    }

    @Test
    void  testCustomMerge(){
        ShoppingList shoppingListReplica1 = new ShoppingList("listA", 1);
        ShoppingList shoppingListReplica2 = new ShoppingList("listA", 2);
        ShoppingListItem shoppingListItem = new ShoppingListItem(2, ShoppingListItem.ItemType.QUANTITY);
        shoppingListItem.getTarget().increment();
        shoppingListItem.getTarget().increment();
        shoppingListItem.getAcquired().increment();
        //target should be 2

        shoppingListReplica2.getShoppingListItems().add("apple", shoppingListItem);
        shoppingListReplica1.merge(shoppingListReplica2);
    }


    @Test
    public void testJsonSerializationAndDeserialization() throws Exception {
        ShoppingList original = new ShoppingList("Groceries",1);

        // Serialize to JSON
        String json = original.toJson();
        assertNotNull(json);
        assertTrue(json.contains("Groceries"));

        // Deserialize from JSON
        ShoppingList fromJson = ShoppingList.fromJson(json);
        assertNotNull(fromJson);
        assertEquals(original.getId(), fromJson.getId());
    }

    @Test
    public void testSmileBinarySerializationAndDeserialization() {
        ShoppingList original = new ShoppingList("Electronics", 1);

        // Serialize to Smile binary
        byte[] binary = original.toBinaryJson();
        assertNotNull(binary);
        assertTrue(binary.length > 0);

        // Deserialize from Smile binary
        ShoppingList fromBinary = ShoppingList.fromBinaryJson(binary);
        assertNotNull(fromBinary);
        assertEquals(original.getId(), fromBinary.getId());
    }

    @Test
    public void mergeCopiesItemStateAcrossReplicas() {
        ShoppingList replica1 = new ShoppingList("listA", 1);
        ShoppingList replica2 = new ShoppingList("listA", 2);
        ShoppingListItem item = new ShoppingListItem(2, ShoppingListItem.ItemType.QUANTITY);
        item.getTarget().increment();
        item.getTarget().increment();
        item.getAcquired().increment();

        replica2.getShoppingListItems().add("apple", item);

        replica1.merge(replica2);

        ShoppingListItem merged = replica1.getShoppingListItems().getShoppingListItemValue("apple");
        assertNotNull(merged, "Merged list should contain the remote item");
        assertEquals(2, merged.getTarget().getValue());
        assertEquals(1, merged.getAcquired().getValue());
        assertEquals(ShoppingListItem.ItemType.QUANTITY, merged.getItemType().getValue());
    }



}
