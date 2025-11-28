import { AWMap } from "./AWMap.js"
import { LWWRegister } from "./LWWRegister.js"
import { ShoppingListItem } from "./ShoppingListItem.js"

export class ShoppingList {
    constructor(id, replicaId = 0) {
        this.id = id
        this.replicaId = replicaId
        this.shoppingListItems = new AWMap(replicaId)
        this.deleted = new LWWRegister(false)
    }

    getId() {
        return this.id
    }

    getShoppingListItems() {
        return this.shoppingListItems
    }

    getDeleted() {
        return this.deleted
    }

    addItem(itemId, itemInit = {}) {
        const item = itemInit instanceof ShoppingListItem
            ? itemInit
            : ShoppingListItem.fromSerializable(itemInit, this.replicaId)
        this.shoppingListItems.add(itemId, item)
        return item
    }

    removeItem(itemId, itemValue) {
        this.shoppingListItems.remove(itemId, itemValue)
    }

    merge(other) {
        if (!(other instanceof ShoppingList)) return
        this.shoppingListItems.merge(other.shoppingListItems)
        this.deleted.merge(other.deleted)
    }

    toSerializable() {
        return {
            id: this.id,
            shoppingListItems: this.shoppingListItems.toSerializable(value => value.toSerializable()),
            deleted: this.deleted.toSerializable(),
        }
    }

    static fromSerializable(serialized, replicaId = 0) {
        if (!serialized || typeof serialized !== "object") {
            return new ShoppingList("", replicaId)
        }
        const list = new ShoppingList(serialized.id, replicaId)
        list.shoppingListItems = AWMap.fromSerializable(serialized.shoppingListItems, {
            replicaId,
            valueDeserializer: payload => ShoppingListItem.fromSerializable(payload, replicaId),
        })
        list.deleted = LWWRegister.fromSerializable(serialized.deleted, false)
        return list
    }
}
