import { LWWRegister } from "./LWWRegister.js"
import { ShoppingListItem } from "./ShoppingListItem.js"
import { ShoppingListItemMap } from "./ShoppingListItemMap.js"

export class ShoppingList {
    constructor(id, replicaId = 0) {
        this.id = id
        this.replicaId = replicaId
        this.shoppingListItems = new ShoppingListItemMap(replicaId)
        this.deleted = new LWWRegister(false)
    }

    getId() {
        return this.id
    }

    getShoppingListItems() {
        return this.shoppingListItems
    }

    getReplicaId() {
        return this.replicaId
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

    removeItem(itemId) {
        this.shoppingListItems.remove(itemId)
    }

    merge(other) {
        if (!(other instanceof ShoppingList)) return
        this.shoppingListItems.merge(other.shoppingListItems)
        this.deleted.merge(other.deleted)
        return this
    }

    toSerializable() {
        return {
            id: this.id,
            replicaId: this.replicaId,
            shoppingListItems: this.shoppingListItems.toSerializable(),
            deleted: this.deleted.toSerializable(),
        }
    }

    static fromSerializable(serialized, replicaId = 0) {
        if (!serialized || typeof serialized !== "object") {
            return new ShoppingList("", replicaId)
        }
        const resolvedReplicaId = serialized.replicaId ?? replicaId
        const list = new ShoppingList(serialized.id, resolvedReplicaId)
        list.shoppingListItems = ShoppingListItemMap.fromSerializable(serialized.shoppingListItems, resolvedReplicaId)
        list.deleted = LWWRegister.fromSerializable(serialized.deleted, false)
        return list
    }
}
