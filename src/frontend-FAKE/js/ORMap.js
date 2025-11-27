import { ORSet } from "./ORSet.js"

export class ORMap {
    constructor(replicaId) {
        this.map = new Map();
        this.replicaId = replicaId;
    }

    /** Adds a value to the ORSet under the given key. */
    add(key, value) {
        if (!this.map.has(key)) this.map.add(key, new ORSet(this.replicaId).add(value));
    }

    /** Removes a specific value from the ORSet under the given key. */
    remove(key, value) {
        if (map.has(key)) {
            map.get(key).remove(value);
        }
    }

    /** Removes an entire key and its associated ORSet. */
    removeKey(key) {
        map.delete(key);
    }

    /** Returns a snapshot of all keys and their visible values. */
    getEntries() {
        const result = new Map();
        for (const entry of map.entries()) {
            const values = entry.value.getValues();
            if (values.size > 0) {
                result.add(entry.key, values);
            }
        }
        return result;
    }

    /** Merges this ORMap with another replica’s ORMap. */
    merge(other) {
        other.map.forEach((key, otherSet) => {
            if (!this.map.has(key)) this.map.add(key, new ORSet(this.replicaId)).merge(otherSet);
        });
    }

    toString() {
        return "ORMap{" +
                "replicaId=" + this.replicaId +
                ", entries=" + this.getEntries() +
                '}';
    }
}
