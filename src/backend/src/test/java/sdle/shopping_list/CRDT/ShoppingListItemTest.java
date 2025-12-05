package sdle.shopping_list.CRDT;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShoppingListItemTest {

    @Test
    void testInitialState() {
        ShoppingListItem item = new ShoppingListItem(1, ShoppingListItem.ItemType.CHECKBOX);

        assertEquals(0, item.getTarget().getValue());
        assertEquals(0, item.getAcquired().getValue());
        assertFalse(item.isChecked().getValue());
        assertEquals(ShoppingListItem.ItemType.CHECKBOX, item.getItemType().getValue());
    }

    @Test
    void testIncrementTarget() {
        ShoppingListItem item = new ShoppingListItem(1, ShoppingListItem.ItemType.QUANTITY);

        item.getTarget().increment();
        item.getTarget().increment();

        assertEquals(2, item.getTarget().getValue());
    }

    @Test
    void testAcquiredIncrementDecrement() {
        ShoppingListItem item = new ShoppingListItem(1, ShoppingListItem.ItemType.QUANTITY);

        item.getAcquired().increment();
        item.getAcquired().increment();
        item.getAcquired().decrement();

        assertEquals(1, item.getAcquired().getValue());
    }

    @Test
    void testCheckUncheckLWW() throws InterruptedException {
        ShoppingListItem item = new ShoppingListItem(1, ShoppingListItem.ItemType.CHECKBOX);

        item.check();
        assertTrue(item.isChecked().getValue());

        Thread.sleep(5);
        item.uncheck();

        assertFalse(item.isChecked().getValue());
    }

    @Test
    void testItemTypeLWW() throws InterruptedException {
        ShoppingListItem item = new ShoppingListItem(1, ShoppingListItem.ItemType.QUANTITY);

        // simulate a later timestamp
        Thread.sleep(5);
        LWWRegister<ShoppingListItem.ItemType> reg =
                new LWWRegister<>(ShoppingListItem.ItemType.CHECKBOX);

        item.getItemType().merge(reg);

        assertEquals(ShoppingListItem.ItemType.CHECKBOX, item.getItemType().getValue());
    }

    @Test
    void testMergeCounters() {
        ShoppingListItem i1 = new ShoppingListItem(1, ShoppingListItem.ItemType.QUANTITY);
        ShoppingListItem i2 = new ShoppingListItem(2, ShoppingListItem.ItemType.QUANTITY);

        // replica 1: +2
        i1.getTarget().increment();
        i1.getTarget().increment();

        // replica 2: +1 then -1
        i2.getTarget().increment();
        i2.getTarget().decrement();

        i1.merge(i2);

        // merged: (2+1) - (0+1) = 2
        assertEquals(2, i1.getTarget().getValue());
        assertEquals(0, i2.getTarget().getValue()); // unaffected
    }


    @Test
    void testMergeCheckLWW() throws InterruptedException {
        ShoppingListItem i1 = new ShoppingListItem(1, ShoppingListItem.ItemType.CHECKBOX);
        ShoppingListItem i2 = new ShoppingListItem(2, ShoppingListItem.ItemType.CHECKBOX);

        i1.check();
        Thread.sleep(5);
        i2.uncheck(); // later timestamp "wins"

        i1.merge(i2);

        assertFalse(i1.isChecked().getValue());
    }

    @Test
    void testMergeKeepsIndependentFields() {
        ShoppingListItem i1 = new ShoppingListItem(1, ShoppingListItem.ItemType.QUANTITY);
        ShoppingListItem i2 = new ShoppingListItem(2, ShoppingListItem.ItemType.QUANTITY);

        i1.getTarget().increment();     // target = 1
        i2.getAcquired().increment();   // acquired = 1

        i1.merge(i2);

        assertEquals(1, i1.getTarget().getValue());
        assertEquals(1, i1.getAcquired().getValue());
    }

    @Test
    void testMergeDoesNotChangeOtherReplica() {
        ShoppingListItem i1 = new ShoppingListItem(1, ShoppingListItem.ItemType.CHECKBOX);
        ShoppingListItem i2 = new ShoppingListItem(2, ShoppingListItem.ItemType.CHECKBOX);

        i1.getTarget().increment();
        i2.getTarget().increment();
        i2.getTarget().increment();

        i1.merge(i2);

        // i2 MUST remain unchanged
        assertEquals(2, i2.getTarget().getValue());
    }
}
