export class GCounter {
    constructor(nodeId) {
        this.nodeId = nodeId;
        this.counters = new Map();
        this.counters.set(nodeId, 0);
    }

    /*
    increment() {
        this.counters.set(this.nodeId, this.counters.get(this.nodeId) + 1);
    }
    */

    increment(amount) {
        this.counters.set(this.nodeId, this.counters.get(this.nodeId) + amount);
    }

    getValue() {
        return [...this.counters.values()].reduce((sum, number) => sum + number);
    }

    merge(other) {
        other.counters.forEach((value, key, _) => {
            if (this.counters.has(key)) this.counters.set(key, Math.max(this.counters.getOrDefault(key, 0), value));
            else this.counters.set(key, value);
        });
    }

    toString() {
        return "GCounter{" +
                "counters=" + this.counters +
                '}';
    }

    toSerializable() {
        const counters = {}
        this.counters.forEach((value, key) => {
            counters[key] = value
        })
        return {
            nodeId: this.nodeId,
            counters,
        }
    }

    static fromSerializable(serialized, defaultNodeId = 0) {
        if (!serialized || typeof serialized !== "object") {
            return new GCounter(defaultNodeId)
        }
        const nodeId = serialized.nodeId ?? defaultNodeId
        const counter = new GCounter(nodeId)
        counter.counters = new Map()
        const source = serialized.counters ?? {}
        Object.entries(source).forEach(([key, value]) => {
            const parsedKey = Number.isNaN(Number(key)) ? key : Number(key)
            counter.counters.set(parsedKey, value)
        })
        if (!counter.counters.has(nodeId)) {
            counter.counters.set(nodeId, counter.counters.get(nodeId) ?? 0)
        }
        return counter
    }
}