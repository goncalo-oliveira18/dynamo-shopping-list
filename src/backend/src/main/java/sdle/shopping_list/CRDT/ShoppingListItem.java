package sdle.shopping_list.CRDT;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;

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
public class ShoppingListItem implements CRDTSingleMergeable<ShoppingListItem> {
    @JsonProperty("target")
    private  PNCounter<Integer> target;
    @JsonProperty("acquired")
    private  PNCounter<Integer> acquired;
    @JsonProperty("checked")
    private final LWWRegister<Boolean> checked;
    @JsonProperty("itemType")
    private  ItemType itemType;

    public ShoppingListItem(int replicaId, ItemType itemType) {
        this.target = new PNCounter<>(replicaId);
        this.acquired = new PNCounter<>(replicaId);
        this.checked = new LWWRegister<>(false);
        this.itemType = itemType;
    }

    // Copy constructor (useful for merge results)
    @JsonCreator
    public ShoppingListItem(@JsonProperty("target") PNCounter<Integer> target,
                            @JsonProperty("acquired") PNCounter<Integer> acquired,
                            @JsonProperty("checked") LWWRegister<Boolean> checked,
                            @JsonProperty("itemType") ItemType itemType) {
        this.target = target != null ? target : new PNCounter<>(null);
        this.acquired = acquired != null ? acquired : new PNCounter<>(null);
        this.checked = checked != null ? checked : new LWWRegister<>(false);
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
    @Override
    public synchronized ShoppingListItem merge(ShoppingListItem other) {
        this.target.merge(other.target);
        this.acquired.merge(other.acquired);
        this.checked.merge(other.checked);
        return this;
    }

    /** Getters for current values */
    public PNCounter<Integer> getTarget() {
        return target;
    }

    public PNCounter<Integer> getAcquired() {
        return acquired;
    }

    public LWWRegister<Boolean> isChecked() {
        return checked;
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
