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
    constructor(replicaId, itemType = ShoppingListItem.ItemType.QUANTITY) {
        this.replicaId = replicaId
        this.target = new PNCounter(replicaId)
        this.acquired = new PNCounter(replicaId)
        this.checked = new LWWRegister(false)
        this.itemType = new LWWRegister(itemType)
    }

    /** Increase the target quantity */
    incrementTarget(amount = 1) {
        this.target.increment(amount)
    }

    /** Decrease the target quantity */
    decrementTarget(amount = 1) {
        this.target.decrement(amount)
    }

    /** Increase the acquired quantity */
    incrementAcquired(amount = 1) {
        this.acquired.increment(amount)
    }

    /** Decrease the acquired quantity */
    decrementAcquired(amount = 1) {
        this.acquired.decrement(amount)
    }

    /** Mark the item as checked */
    check() {
        this.checked.set(true)
    }

    /** Mark the item as unchecked */
    uncheck() {
        this.checked.set(false)
    }

    /** Merge another ShoppingListItem into this one */
    merge(other) {
        if (!(other instanceof ShoppingListItem)) return this
        this.target.merge(other.target)
        this.acquired.merge(other.acquired)
        this.checked.merge(other.checked)
        this.itemType.merge(other.itemType)
        return this
    }

    /** Getters for current values */
    getTarget() {
        return this.target
    }

    getAcquired() {
        return this.acquired
    }

    getChecked() {
        return this.checked
    }

    getItemType() {
        return this.itemType
    }

    getReplicaId() {
        return this.replicaId
    }

    getTargetValue() {
        return this.target.getValue()
    }

    getAcquiredValue() {
        return this.acquired.getValue()
    }

    isCheckedValue() {
        return this.checked.getValue()
    }

    getItemTypeValue() {
        return this.itemType.getValue()
    }

    toString() {
        return "ShoppingListItem{" +
                "target=" + this.getTargetValue() +
                ", acquired=" + this.getAcquiredValue() +
                ", checked=" + this.isCheckedValue() +
                '}'
    }

    equals(o) {
        if (this === o) return true;
        if (!(o instanceof ShoppingListItem)) return false;
        return this.target === o.target &&
                this.acquired === o.acquired &&
                this.checked === o.checked;
    }

    toSerializable() {
        return {
            replicaId: this.replicaId,
            target: this.target.toSerializable(),
            acquired: this.acquired.toSerializable(),
            checked: this.checked.toSerializable(),
            itemType: this.itemType.toSerializable(),
        }
    }

    static fromSerializable(serialized, replicaId = 0) {
        if (!serialized || typeof serialized !== "object") {
            return new ShoppingListItem(replicaId)
        }
        const resolvedReplica = serialized.replicaId ?? replicaId
        const typeRegister = LWWRegister.fromSerializable(serialized.itemType, ShoppingListItem.ItemType.QUANTITY)
        const item = new ShoppingListItem(resolvedReplica, typeRegister.getValue())
        item.target = PNCounter.fromSerializable(serialized.target, resolvedReplica)
        item.acquired = PNCounter.fromSerializable(serialized.acquired, resolvedReplica)
        item.checked = LWWRegister.fromSerializable(serialized.checked, false)
        item.itemType = typeRegister
        return item
    }
}

ShoppingListItem.ItemType = {
    CHECKBOX: "CHECKBOX",
    QUANTITY: "QUANTITY",
}
