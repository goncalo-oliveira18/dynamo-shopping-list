import { ORSet } from "./ORSet.js"

export class ORMap {
    constructor(replicaId) {
        this.replicaId = replicaId
        this.map = new Map()
    }

    add(key, value) {
        if (!this.map.has(key)) {
            this.map.set(key, new ORSet(this.replicaId))
        }
        this.map.get(key).add(value)
    }

    remove(key, value) {
        const orSet = this.map.get(key)
        if (orSet) {
            orSet.remove(value)
        }
    }

    removeKey(key) {
        this.map.delete(key)
    }

    getMap() {
        return new Map(this.map)
    }

    getReplicaId() {
        return this.replicaId
    }

    getEntries() {
        const result = new Map()
        this.map.forEach((value, key) => {
            const values = value.getValues()
            if (values.size > 0) {
                result.set(key, values)
            }
        })
        return result
    }

    merge(other) {
        if (!(other instanceof ORMap)) return this
        other.map.forEach((otherSet, key) => {
            const target = this.map.get(key) ?? new ORSet(this.replicaId)
            target.merge(otherSet)
            this.map.set(key, target)
        })
        return this
    }

    toString() {
        return "ORMap{" +
                "replicaId=" + this.replicaId +
                ", entries=" + JSON.stringify(Object.fromEntries(
                    [...this.getEntries()].map(([k, v]) => [k, [...v]])
                )) +
                '}'
    }

    toSerializable(valueSerializer = value => value) {
        const map = {}
        this.map.forEach((orSet, key) => {
            map[key] = orSet.toSerializable(valueSerializer)
        })
        return {
            replicaId: this.replicaId,
            map,
        }
    }

    static fromSerializable(serialized, { replicaId = 0, valueDeserializer = value => value } = {}) {
        if (!serialized || typeof serialized !== "object") {
            return new ORMap(replicaId)
        }
        const map = new ORMap(serialized.replicaId ?? replicaId)
        const entries = serialized.map ?? {}
        Object.entries(entries).forEach(([key, payload]) => {
            map.map.set(
                key,
                ORSet.fromSerializable(payload, {
                    replicaId: map.replicaId,
                    valueDeserializer,
                })
            )
        })
        return map
    }
}
