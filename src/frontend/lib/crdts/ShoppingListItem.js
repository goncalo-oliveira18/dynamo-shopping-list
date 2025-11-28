import { PNCounter } from "./PNCounter.js"
import { LWWRegister } from "./LWWRegister.js"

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
export class ShoppingListItem {
    constructor(replicaId) {
        this.target = new PNCounter(replicaId);
        this.acquired = new PNCounter(replicaId);
        this.checked = new LWWRegister(false);
        this.itemType = ShoppingListItem.ItemType?.QUANTITY ?? "QUANTITY";
    }

    // Copy constructor (useful for merge results)
    ShoppingListItem(target, acquired, checked) {
        this.target = target;
        this.acquired = acquired;
        this.checked = checked;
    }

    /** Increase the target quantity */
    incrementTarget(amount) {
        this.target.increment(amount);
    }

    /** Decrease the target quantity */
    decrementTarget(amount) {
        this.target.decrement(amount);
    }

    /** Increase the acquired quantity */
    incrementAcquired(amount) {
        this.acquired.increment(amount);
    }

    /** Decrease the acquired quantity */
    decrementAcquired(amount) {
        this.acquired.decrement(amount);
    }

    /** Mark the item as checked */
    check() {
        this.checked.set(true);
    }

    /** Mark the item as unchecked */
    uncheck() {
        this.checked.set(false);
    }

    /** Merge another ShoppingListItem into this one */
    merge(other) {
        this.target.merge(other.target);
        this.acquired.merge(other.acquired);
        this.checked.merge(other.checked);
        if (other.itemType) {
            this.itemType = other.itemType;
        }
    }

    /** Getters for current values */
    getTarget() {
        return this.target.getValue();
    }

    getAcquired() {
        return this.acquired.getValue();
    }

    isChecked() {
        return this.checked.getValue();
    }

    toString() {
        return "ShoppingListItem{" +
                "target=" + this.getTarget() +
                ", acquired=" + this.getAcquired() +
                ", checked=" + this.isChecked() +
                '}';
    }

    equals(o) {
        if (this === o) return true;
        if (!(o instanceof ShoppingListItem)) return false;
        return this.target === o.target &&
                this.acquired === o.acquired &&
                this.checked === o.checked;
    }

    /*
    hashCode() {
        return Objects.hash(target, acquired, checked);
    }
    */

    toSerializable() {
        return {
            target: this.target.toSerializable(),
            acquired: this.acquired.toSerializable(),
            checked: this.checked.toSerializable(),
            itemType: this.itemType ?? ShoppingListItem.ItemType?.QUANTITY,
        }
    }

    static fromSerializable(serialized, replicaId = 0) {
        if (!serialized || typeof serialized !== "object") {
            return new ShoppingListItem(replicaId)
        }
        const item = new ShoppingListItem(replicaId)
        if (serialized.itemType) {
            item.itemType = serialized.itemType
        }
        item.target = PNCounter.fromSerializable(serialized.target, replicaId)
        item.acquired = PNCounter.fromSerializable(serialized.acquired, replicaId)
        item.checked = LWWRegister.fromSerializable(serialized.checked, false)
        return item
    }
}

ShoppingListItem.ItemType = {
    CHECKBOX: "CHECKBOX",
    QUANTITY: "QUANTITY",
}
