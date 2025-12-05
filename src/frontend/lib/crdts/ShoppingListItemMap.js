import { AWSet } from "./AWSet.js"
import { ShoppingListItem } from "./ShoppingListItem.js"

export class ShoppingListItemMap {
    constructor(replicaId, { keys = null, values = null } = {}) {
        this.replicaId = replicaId
        this.keys = keys instanceof AWSet ? keys : new AWSet(replicaId)
        this.values = values instanceof Map ? new Map(values) : new Map()
    }

    getReplicaId() {
        return this.replicaId
    }

    setReplicaId(replicaId) {
        this.replicaId = replicaId
        this.keys.setReplicaId(replicaId)
    }

    getKeys() {
        return this.keys
    }

    getValues() {
        return new Map(this.values)
    }

    get(key) {
        return this.values.get(key) ?? null
    }

    add(key, value) {
        this.values.set(key, value)
        this.keys.add(key)
    }

    remove(key) {
        if (this.values.delete(key)) {
            this.keys.remove(key)
        }
    }

    merge(other) {
        if (!(other instanceof ShoppingListItemMap)) return this

        const oldKeys = new Set(this.keys.getElements())
        this.keys.merge(other.keys)

        for (const key of oldKeys) {
            if (!this.keys.contains(key)) {
                this.values.delete(key)
            }
        }

        for (const [key, remoteValue] of other.values.entries()) {
            if (this.values.has(key)) {
                this.values.get(key)?.merge(remoteValue)
            } else if (this.keys.contains(key)) {
                const serialized = remoteValue?.toSerializable?.() ?? remoteValue
                const cloned = ShoppingListItem.fromSerializable(serialized, this.replicaId)
                this.values.set(key, cloned)
            }
        }
        return this
    }

    getAll() {
        return new Map(this.values)
    }

    toSerializable() {
        const values = {}
        this.values.forEach((value, key) => {
            values[key] = value?.toSerializable?.() ?? null
        })
        return {
            replicaId: this.replicaId,
            keys: this.keys.toSerializable(v => v),
            values,
            shoppingListItemValues: values,
        }
    }

    static fromSerializable(serialized, replicaId = 0) {
        if (!serialized || typeof serialized !== "object") {
            return new ShoppingListItemMap(replicaId)
        }
        const resolvedReplicaId = serialized.replicaId ?? replicaId
        const keys = AWSet.fromSerializable(serialized.keys, { replicaId: resolvedReplicaId })
        const map = new ShoppingListItemMap(resolvedReplicaId, { keys })
        const serializedValues = typeof serialized.shoppingListItemValues === "object" && serialized.shoppingListItemValues !== null
            ? serialized.shoppingListItemValues
            : serialized.values
        const entries = serializedValues && typeof serializedValues === "object"
            ? Object.entries(serializedValues)
            : []
        entries.forEach(([key, payload]) => {
            map.values.set(key, ShoppingListItem.fromSerializable(payload, resolvedReplicaId))
        })
        return map
    }
}
