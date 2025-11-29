import { Dot } from "./Dot.js"
import { DotValue } from "./DotValue.js"

export class AWSet {
    constructor(replicaId, elements = null, dot = null) {
        this.replicaId = replicaId
        this.elements = elements instanceof Set ? new Set(elements) : new Set()
        this.dot = dot instanceof Dot ? dot : new Dot()
    }

    add(value) {
        const counter = this.dot.increment(this.replicaId)
        this.elements.add(new DotValue(this.replicaId, counter, value))
    }

    remove(value) {
        this.elements = new Set([...this.elements].filter(e => e.value !== value))
    }

    getValues() {
        return new Set([...this.elements].map(e => e.value))
    }

    getElements() {
        return new Set(this.elements)
    }

    merge(other) {
        if (!(other instanceof AWSet)) return this
        const merged = new Set(this.elements)

        other.elements.forEach(e => {
            if (!this.dot.hasSeen(e.id, e.event)) {
                merged.add(e)
            }
        })

        this.elements.forEach(e => {
            if (!other.dot.hasSeen(e.id, e.event)) {
                merged.add(e)
            }
        })

        this.elements = merged
        this.dot.merge(other.dot)
        return this
    }

    getDot() {
        return this.dot
    }

    getVersionVector() {
        return this.getDot()
    }

    getReplicaId() {
        return this.replicaId
    }

    setReplicaId(replicaId) {
        this.replicaId = replicaId
    }

    toString() {
        return "AWSet{" +
                "replicaId=" + this.replicaId +
                ", elements=" + JSON.stringify([...this.getValues()]) +
                ", versionVector=" + this.dot +
                '}'
    }

    toSerializable(valueSerializer = value => value) {
        return {
            replicaId: this.replicaId,
            elements: [...this.elements].map(element => element.toSerializable(valueSerializer)),
            dot: this.dot.toSerializable(),
        }
    }

    static fromSerializable(serialized, { replicaId = 0, valueDeserializer = value => value } = {}) {
        if (!serialized || typeof serialized !== "object") {
            return new AWSet(replicaId)
        }
        const resolvedReplicaId = replicaId ?? serialized.replicaId ?? 0
        const set = new AWSet(resolvedReplicaId)
        set.elements = new Set()
        const entries = Array.isArray(serialized.elements) ? serialized.elements : []
        entries.forEach(entry => {
            const dotValue = DotValue.fromSerializable(entry, valueDeserializer)
            if (dotValue) {
                set.elements.add(dotValue)
            }
        })
        set.dot = Dot.fromSerializable(serialized.dot)
        return set
    }
}