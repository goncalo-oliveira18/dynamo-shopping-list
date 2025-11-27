import { AWSet } from "./AWSet.js";

export class AWMap {
    constructor(replicaId) {
        this.replicaId = replicaId;
        this.map = new Map();
    }

    // Adds a key-value pair to the map.
    add(key, value) {
        const awset = new AWSet(this.replicaId);
        awset.add(value);
        if (!this.map.has(key)) this.map.set(key, awset);
    }

    // Removes a specific value for a given key.
    remove(key, value) {
        const awSet = this.map.get(key);
        if (awSet != null) {
            awSet.remove(value);
            if (awSet.getValues().size == 0) {
                this.map.delete(key); // Remove the key if its set becomes empty.
            }
        }
    }

    // Retrieves the current set of values for a given key.
    get(key) {
        const awSet = this.map.get(key);
        return awSet != null ? awSet.getValues() : new Set();
    }

    // Retrieves all key-value pairs in the map.
    getAll() {
        const map = new Map();
        this.map.forEach((value, key, _) => {
            map.set(key, value.getValues());
        })

        return map;
    }

    // Merges the current map with another AWMap, ensuring causal consistency.
    merge(other) {
        other.map.forEach((otherSet, key, _) => {
            if (this.map.has(key)) this.map.set(key, this.map.get(key).merge(otherSet));
            else this.map.set(key, otherSet);
        });
    }

    toString() {
        return "AWMap{" +
                "replicaId=" + this.replicaId +
                ", map=" + this.getAll() +
                '}';
    }
}
