package sdle.shopping_list.CRDT;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertTrue;

class SerializationSnapshotTest {

    @Test
    void writesDeterministicSnapshot() throws Exception {
        ShoppingList shoppingList = buildShoppingList();
        Path outputDir = Path.of("build", "tmp");
        Files.createDirectories(outputDir);
        Path outputFile = outputDir.resolve("java-shopping-list.json");

        writeJson(shoppingList, outputFile);
        assertTrue(Files.exists(outputFile), "Snapshot file was not created");
    }

    private ShoppingList buildShoppingList() {
        ShoppingListItemMap<String> items = new ShoppingListItemMap<>(0);
        ShoppingListItem item = new ShoppingListItem(
                0,
                buildTargetCounter(),
                buildAcquiredCounter(),
                new LWWRegister<>(false, Instant.EPOCH),
                new LWWRegister<>(ShoppingListItem.ItemType.QUANTITY, Instant.EPOCH)
        );
        items.add("item1", item);
        return new ShoppingList(
                "list1",
                items,
                new LWWRegister<>(false, Instant.EPOCH),
                0
        );
    }

    private PNCounter buildTargetCounter() {
        PNCounter target = new PNCounter(0);
        target.increment();
        target.increment();
        target.increment();
        return target;
    }

    private PNCounter buildAcquiredCounter() {
        PNCounter acquired = new PNCounter(0);
        acquired.increment();
        return acquired;
    }

    private void writeJson(ShoppingList list, Path outputFile) throws IOException {
        ObjectMapper mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        mapper.writeValue(outputFile.toFile(), list);
    }
}
