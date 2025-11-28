package sdle.shopping_list.CRDT;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;

public class SerializationSnapshotTest {

    @Test
    void writeShoppingListSnapshot() throws Exception {
        ShoppingList list = buildShoppingListSnapshot();
        String json = list.toJson();
        Path output = Path.of("build", "tmp", "java-shopping-list.json");
        Files.createDirectories(output.getParent());
        Files.writeString(output, json);
        assertFalse(json.isBlank(), "Serialized JSON should not be blank");
    }

    private ShoppingList buildShoppingListSnapshot() {
        PNCounter<Integer> target = new PNCounter<>(0);
        target.increment(3);

        PNCounter<Integer> acquired = new PNCounter<>(0);
        acquired.increment(1);

        LWWRegister<Boolean> checked = new LWWRegister<>(false, Instant.ofEpochMilli(0));
        ShoppingListItem item = new ShoppingListItem(target, acquired, checked, ShoppingListItem.ItemType.QUANTITY);

        AWMap<String, ShoppingListItem> items = new AWMap<>(0);
        items.add("item1", item);

        LWWRegister<Boolean> deleted = new LWWRegister<>(false, Instant.ofEpochMilli(0));

        return new ShoppingList("list1", items, deleted);
    }
}