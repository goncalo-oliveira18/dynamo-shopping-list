package sdle.shopping_list.CRDT;

import java.util.Objects;

/**
 * A CRDT representation of a shopping list item.
 *
 * Fields:
 *  - target: how many items are needed (PN-Counter)
 *  - acquired: how many have been acquired (PN-Counter)
 *  - checked: whether the item is marked as done (LWW-Register<Boolean>)
 *
 * Each field is itself a CRDT and can be merged independently.
 */
public class ShoppingListItem {
    private final PNCounter<Integer> target;
    private final PNCounter<Integer> acquired;
    private final LWWRegister<Boolean> checked;
    private final ItemType itemType;

    public ShoppingListItem(int replicaId, ItemType itemType) {
        this.target = new PNCounter<>(replicaId);
        this.acquired = new PNCounter<>(replicaId);
        this.checked = new LWWRegister<>(false);
        this.itemType = itemType;
    }

    // Copy constructor (useful for merge results)
    public ShoppingListItem(PNCounter<Integer> target, PNCounter<Integer> acquired, LWWRegister<Boolean> checked, ItemType itemType) {
        this.target = target;
        this.acquired = acquired;
        this.checked = checked;
        this.itemType = itemType;
    }

    /** Increase the target quantity */
    public synchronized void incrementTarget(int amount) {
        target.increment(amount);
    }

    /** Decrease the target quantity */
    public synchronized void decrementTarget(int amount) {
        target.decrement(amount);
    }

    /** Increase the acquired quantity */
    public synchronized void incrementAcquired(int amount) {
        acquired.increment(amount);
    }

    /** Decrease the acquired quantity */
    public synchronized void decrementAcquired(int amount) {
        acquired.decrement(amount);
    }

    /** Mark the item as checked */
    public synchronized void check() {
        checked.set(true);
    }

    /** Mark the item as unchecked */
    public synchronized void uncheck() {
        checked.set(false);
    }

    /** Merge another ShoppingListItem into this one */
    public synchronized void merge(ShoppingListItem other) {
        this.target.merge(other.target);
        this.acquired.merge(other.acquired);
        this.checked.merge(other.checked);
    }

    /** Getters for current values */
    public int getTarget() {
        return target.getValue();
    }

    public int getAcquired() {
        return acquired.getValue();
    }

    public boolean isChecked() {
        return checked.getValue();
    }

    public ItemType getItemType() {
        return itemType;
    }

    @Override
    public String toString() {
        return "ShoppingListItem{" +
                "target=" + getTarget() +
                ", acquired=" + getAcquired() +
                ", checked=" + isChecked() +
                '}';
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ShoppingListItem that)) return false;
        return Objects.equals(target, that.target) &&
                Objects.equals(acquired, that.acquired) &&
                Objects.equals(checked, that.checked);
    }

    @Override
    public int hashCode() {
        return Objects.hash(target, acquired, checked);
    }

    public enum ItemType {
        CHECKBOX,
        QUANTITY
    }

}
