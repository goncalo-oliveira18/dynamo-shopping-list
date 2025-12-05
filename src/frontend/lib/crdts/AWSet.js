import { Dot } from "./Dot.js"
import { ElementDotPair } from "./ElementDotPair.js"

const hasDot = (context, dot) => {
    for (const existing of context) {
        if (existing?.equals(dot)) return true
    }
    return false
}

const addDotIfMissing = (context, dot) => {
    if (!dot) return
    if (!hasDot(context, dot)) {
        context.add(dot)
    }
}

const dotKey = dot => dot?.toKey?.() ?? undefined

export class AWSet {
    constructor(replicaId, set = null, causalContext = null) {
        this.replicaId = replicaId
        this.set = set instanceof Map ? new Map(set) : new Map()
        this.causalContext = new Set()
       
    }

    add(value) {
        const dot = Dot.next(this.replicaId, this.causalContext)
        const pair = new ElementDotPair(value, dot)
        this.set.set(dotKey(dot), pair)
        addDotIfMissing(this.causalContext, dot)
    }

    remove(value) {
        if (value === undefined) return
        const nextSet = new Map()
        for (const [key, pair] of this.set.entries()) {
            if (pair.element === value) {
                addDotIfMissing(this.causalContext, pair.dot)
                continue
            }
            nextSet.set(key, pair)
        }
        this.set = nextSet
    }

    getElements() {
        return new Set([...this.set.values()].map(pair => pair.element))
    }

    contains(value) {
        return [...this.set.values()].some(pair => pair.element === value)
    }

    getReplicaId() {
        return this.replicaId
    }

    setReplicaId(replicaId) {
        this.replicaId = replicaId
    }

    getCausalContext() {
        return new Set(this.causalContext)
    }

    getRawPairs() {
        return new Set(this.set.values())
    }

    merge(other) {
        if (!(other instanceof AWSet)) return this
        const mergedSet = new Map()

        for (const [key, pair] of this.set.entries()) {
            if (other.set.has(key)) {
                mergedSet.set(key, pair)
            }
        }

        for (const pair of this.set.values()) {
            if (!hasDot(other.causalContext, pair.dot)) {
                mergedSet.set(dotKey(pair.dot), pair)
            }
        }

        for (const pair of other.set.values()) {
            if (!hasDot(this.causalContext, pair.dot)) {
                mergedSet.set(dotKey(pair.dot), pair)
            }
        }

        this.set = mergedSet
        for (const dot of other.causalContext) {
            addDotIfMissing(this.causalContext, dot)
        }
        return this
    }

    toString() {
        return "AWSet{" +
                "replicaId=" + this.replicaId +
                ", elements=" + JSON.stringify([...this.getElements()]) +
                ", causalContext=" + JSON.stringify([...this.causalContext].map(dot => dot.toSerializable())) +
                '}'
    }

    toSerializable(valueSerializer = value => value) {
        return {
            replicaId: this.replicaId,
            set: [...this.set.values()].map(pair => pair.toSerializable(valueSerializer)),
            causalContext: [...this.causalContext].map(dot => dot.toSerializable()),
            elements: [...this.getElements()],
        }
    }

    static fromSerializable(serialized, { replicaId = 0, valueDeserializer = value => value } = {}) {
        if (!serialized || typeof serialized !== "object") {
            return new AWSet(replicaId)
        }
        const resolvedReplicaId = replicaId ?? serialized.replicaId ?? 0
        const set = new AWSet(resolvedReplicaId)
        const entries = Array.isArray(serialized.set) ? serialized.set : []
        set.set = new Map()
        entries.forEach(entry => {
            const pair = ElementDotPair.fromSerializable(entry, valueDeserializer)
            if (pair) {
                set.set.set(dotKey(pair.dot), pair)
            }
        })
        const dots = Array.isArray(serialized.causalContext) ? serialized.causalContext : []
        set.causalContext = new Set()
        dots.forEach(payload => {
            const dot = Dot.fromSerializable(payload)
            addDotIfMissing(set.causalContext, dot)
        })
        return set
    }
}