import { ORSet } from "./ORSet.js"

export class ORMap {
    constructor(replicaId) {
        this.map = new Map();
        this.replicaId = replicaId;
    }

    /** Adds a value to the ORSet under the given key. */
    add(key, value) {
        const orset = new ORSet(this.replicaId)
        orset.add(value)
        if (!this.map.has(key)) this.map.set(key, orset);
    }

    /** Removes a specific value from the ORSet under the given key. */
    remove(key, value) {
        if (this.map.has(key)) {
            this.map.get(key).remove(value);
        }
    }

    /** Removes an entire key and its associated ORSet. */
    removeKey(key) {
        this.map.delete(key);
    }

    /** Returns a snapshot of all keys and their visible values. */
    getEntries() {
        const result = new Map();
        this.map.forEach((value, key, _) => {
            const values = value.getValues();
            if (values.size > 0) {
                result.set(key, values);
            }
        });

        return result;
    }

    /** Merges this ORMap with another replica’s ORMap. */
    merge(other) {
        other.map.forEach((otherSet, key, _) => {
            if (this.map.has(key)) {
                const orset = this.map.get(key);
                orset.merge(otherSet);
                this.map.set(key, orset);
            }
            else this.map.set(key, otherSet);
        });
    }

    toString() {
        return "ORMap{" +
                "replicaId=" + this.replicaId +
                ", entries=" + this.getEntries() +
                '}';
    }
}
