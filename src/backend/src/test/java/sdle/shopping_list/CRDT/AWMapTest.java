package sdle.shopping_list.CRDT;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class AWMapTest {

    @Test
    public void testAWMapMerge() {
        AWMap<String, ShoppingListItem> replicaOne = new AWMap<>(1);
        AWMap<String, ShoppingListItem> replicaTwo = new AWMap<>(2);

        ShoppingListItem milkReplicaOne = new ShoppingListItem(1);
        milkReplicaOne.incrementTarget(2);
        ShoppingListItem milkReplicaTwo = new ShoppingListItem(2);
        milkReplicaTwo.incrementTarget(1);

        replicaOne.add("milk", milkReplicaOne);
        replicaTwo.add("milk", milkReplicaTwo);

        ShoppingListItem applesReplicaTwo = new ShoppingListItem(2);
        applesReplicaTwo.incrementTarget(5);
        replicaTwo.add("apples", applesReplicaTwo);

        replicaOne.merge(replicaTwo);

        assertEquals(2, replicaOne.getAll().size(), "Replica one should include all keys after merge");
        assertTrue(replicaOne.getAll().containsKey("milk"));
        assertTrue(replicaOne.getAll().containsKey("apples"));

        ShoppingListItem mergedMilk = replicaOne.getAll().get("milk");
        assertEquals(3, mergedMilk.getTarget(), "Targets should merge causally");

        replicaOne.remove("milk");
        assertFalse(replicaOne.getAll().containsKey("milk"), "Remove should drop key entirely");
    }
}