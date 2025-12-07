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
public class ShoppingListItem implements Mergeable<ShoppingListItem> {

    @JsonProperty("replicaId")
    private Integer replicaId;
    @JsonProperty("target")
    private  PNCounter target;
    @JsonProperty("acquired")
    private  PNCounter acquired;
    @JsonProperty("checked")
    private final LWWRegister<Boolean> checked;
    @JsonProperty("itemType")
    private final LWWRegister<ItemType> itemType;

    @JsonCreator
    public ShoppingListItem(@JsonProperty("replicaId") Integer replicaId, @JsonProperty("target") PNCounter target, @JsonProperty("acquired")  PNCounter acquired, @JsonProperty("checked") LWWRegister<Boolean> checked, @JsonProperty("itemType") LWWRegister<ItemType> itemType) {
        this.replicaId = replicaId;
        this.target = target;
        this.acquired = acquired;
        this.checked = checked;
        this.itemType = itemType;
    }


    public ShoppingListItem(Integer replicaId, ItemType itemType) {
        this.replicaId = replicaId;
        this.target = new PNCounter(replicaId);
        this.acquired = new PNCounter(replicaId);
        this.checked = new LWWRegister<>(false);
        this.itemType = new LWWRegister<>(itemType);
    }

    public ShoppingListItem(Integer replicaId) {
        this.replicaId = replicaId;
        this.target = new PNCounter(replicaId);
        this.acquired = new PNCounter(replicaId);
        this.checked = new LWWRegister<>(false);
        this.itemType = new LWWRegister<>(ItemType.QUANTITY);
    }

    /** Increase the target quantity
    public synchronized void incrementTarget(int amount) {
        target.increment(amount);
    }
    */

    /** Decrease the target quantity */
    public synchronized void decrementTarget() {
        target.decrement();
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
    public synchronized void merge(ShoppingListItem other) {
        this.target.merge(other.target);
        this.acquired.merge(other.acquired);
        this.checked.merge(other.checked);
        this.itemType.merge(other.itemType);
    }

    /** Getters for current values */
    public PNCounter getTarget() {
        return target;
    }

    public PNCounter getAcquired() {
        return acquired;
    }

    public LWWRegister<Boolean> isChecked() {
        return checked;
    }

    public LWWRegister<ItemType> getItemType() {
        return itemType;
    }

    public LWWRegister<Boolean> getChecked() {
        return checked;
    }

    public Integer getReplicaId() {
        return replicaId;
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
