import { Dot } from "./Dot.js"
import { DotValue } from "./DotValue.js"

export class AWSet {
    constructor(replicaId) {
        this.replicaId = replicaId;
        this.elements = new Set();
        this.dot = new Dot();
    }

    // Adds a value to the set, associating it with the current replica's next event counter.
    add(value) {
        const counter = this.dot.increment(this.replicaId);
        this.elements.add(new DotValue(this.replicaId, counter, value));
    }

    // Removes all occurrences of the specified value from the set.
    remove(value) {
        this.elements = new Set([...this.elements].filter(e => e.value != value));
    }

    // Retrieves the current set of values, excluding metadata.
    getValues() {
        return new Set([...this.elements].map(e => e.value));
    }

    // Merges the current set with another AWSet, ensuring causal consistency.
    merge(other) {
        const merged = new Set(this.elements);

        // Add elements from the other set that this replica has not seen.
        for (const e of other.elements) {
            if (!this.dot.hasSeen(e.id, e.event)) {
                merged.add(e);
            }
        }

        // Retain elements that the other replica has not seen.
        for (const e of this.elements) {
            if (!other.dot.hasSeen(e.id, e.event)) {
                merged.add(e);
            }
        }

        this.elements = merged;
        this.dot.merge(other.dot);
    }

    // Returns the version vector associated with this set.
    getVersionVector() {
        return this.dot;
    }

    // Returns the replica ID of this set.
    getReplicaId() {
        return this.replicaId;
    }

    toString() {
        return "AWSet{" +
                "replicaId=" + this.replicaId +
                ", elements=" + this.getValues() +
                ", versionVector=" + this.dot +
                '}';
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
        const set = new AWSet(serialized.replicaId ?? replicaId)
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