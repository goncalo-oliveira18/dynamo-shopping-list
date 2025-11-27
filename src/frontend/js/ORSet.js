import { Dot } from "./Dot.js"
import { DotValue } from "./DotValue.js"

export class ORSet {
    constructor(replicaId) {
        this.replicaId = replicaId;
        this.elements = new Set();
        this.dot = new Dot();
    }

    /** Adds a new element with a unique version tag. */
    add(value) {
        const counter = this.dot.increment(this.replicaId);
        this.elements.add(new DotValue(this.replicaId, counter, value));
    }

    /** Removes all currently known instances of this element. */
    remove(value) {
        const counter = this.dot.increment(this.replicaId);

        // Observed-remove semantics: remove only what’s been seen
        this.elements = new Set([...this.elements].filter(e => e.value != value))
    }

    /** Returns all currently visible values. */
    getValues() {
        return new Set([...this.elements].map(e => e.value));
    }

    /** Merges this ORSet with another replica. */
    merge(other) {
        const merged = new Set(this.elements);

        // Include new elements we haven't seen yet
        for (const e of other.elements) {
            if (!this.dot.hasSeen(e.id, e.event)) {
                merged.add(e);
            }
        }

        this.elements = merged;
        this.dot.merge(other.dot);
    }

    getVersionVector() {
        return this.dot;
    }

    toString() {
        return "ORSet{" +
                "replicaId=" + this.replicaId +
                ", values=" + this.getValues() +
                ", versionVector=" + this.dot +
                '}';
    }
}
