import { AWSet } from "./AWSet.js"
import { Dot } from "./Dot.js"
import { DotValue } from "./DotValue.js"

export class AWMap {
    constructor(replicaId) {
        this.replicaId = replicaId
        this.dotContext = new Dot()
        this.keys = new AWSet(replicaId)
        this.values = new Map()
    }

    getReplicaId() {
        return this.replicaId
    }

    setReplicaId(replicaId) {
        this.replicaId = replicaId
        this.keys.setReplicaId(replicaId)
    }

    getDotContext() {
        return new Dot(this.dotContext.getAll())
    }

    setDotContext(dot) {
        this.dotContext = dot instanceof Dot ? dot : Dot.fromSerializable(dot)
    }

    getKeys() {
        return this.keys
    }

    setKeys(keys) {
        this.keys = keys instanceof AWSet ? keys : AWSet.fromSerializable(keys, { replicaId: this.replicaId })
    }

    getValues() {
        return new Map(this.values)
    }

    setValues(values) {
        this.values = values instanceof Map ? new Map(values) : new Map(Object.entries(values || {}))
    }

    getValue(key) {
        return this.values.get(key) ?? null
    }

    latestDot(replica) {
        return this.dotContext.get(replica)
    }

    add(key, value) {
        const current = this.values.get(key)
        if (!current) {
            const event = this.dotContext.increment(this.replicaId)
            this.values.set(key, new DotValue(this.replicaId, event, value))
            this.keys.add(key)
            return
        }

        if (current.value && typeof current.value.merge === "function") {
            current.value.merge(value)
        } else {
            current.value = value
        }
    }

    remove(key) {
        if (this.values.delete(key)) {
            this.keys.remove(key)
        }
    }

    merge(other) {
        if (!(other instanceof AWMap)) return this

        const localKeys = new Set(this.values.keys())
        const otherKeys = new Set(other.values.keys())

        localKeys.forEach(key => {
            if (other.values.has(key)) {
                const localValue = this.values.get(key)
                const incoming = other.values.get(key)
                if (localValue?.value && typeof localValue.value.merge === "function") {
                    localValue.value.merge(incoming.value)
                } else {
                    this.values.set(key, incoming)
                }
            }
        })

        otherKeys.forEach(key => {
            if (!this.values.has(key)) {
                this.values.set(key, other.values.get(key))
            }
        })

        this.keys.merge(other.keys)
        this.dotContext.merge(other.dotContext)
        return this
    }

    getAll() {
        const plain = new Map()
        this.values.forEach((dottedValue, key) => {
            plain.set(key, dottedValue.value)
        })
        return plain
    }

    toString() {
        return "AWMap{" +
                "replicaId=" + this.replicaId +
                ", values=" + JSON.stringify(Object.fromEntries(this.getAll())) +
                '}'
    }

    toSerializable(valueSerializer = value => value) {
        const serializedValues = {}
        this.values.forEach((dotValue, key) => {
            serializedValues[key] = dotValue.toSerializable(valueSerializer)
        })
        return {
            replicaId: this.replicaId,
            dotContext: this.dotContext.toSerializable(),
            keys: this.keys.toSerializable(value => value),
            values: serializedValues,
        }
    }

    static fromSerializable(serialized, { replicaId = 0, valueDeserializer = value => value } = {}) {
        if (!serialized || typeof serialized !== "object") {
            return new AWMap(replicaId)
        }
        const resolvedReplicaId = replicaId ?? serialized.replicaId ?? 0
        const awMap = new AWMap(resolvedReplicaId)
        awMap.dotContext = Dot.fromSerializable(serialized.dotContext)
        awMap.keys = AWSet.fromSerializable(serialized.keys, { replicaId: resolvedReplicaId })
        awMap.values = new Map()
        const entries = serialized.values ?? {}
        Object.entries(entries).forEach(([key, payload]) => {
            const dotValue = DotValue.fromSerializable(payload, valueDeserializer)
            if (dotValue) {
                awMap.values.set(key, dotValue)
            }
        })
        return awMap
    }
}
