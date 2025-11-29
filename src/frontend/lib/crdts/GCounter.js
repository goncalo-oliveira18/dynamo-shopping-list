export class GCounter {
    constructor(nodeId, counters = null) {
        this.nodeId = nodeId
        this.counters = counters instanceof Map ? new Map(counters) : new Map()
        if (!this.counters.has(nodeId)) {
            this.counters.set(nodeId, 0)
        }
    }

    increment(amount = 1) {
        const current = this.counters.get(this.nodeId) ?? 0
        this.counters.set(this.nodeId, current + amount)
    }

    getValue() {
        return [...this.counters.values()].reduce((sum, number) => sum + number, 0)
    }

    merge(other) {
        if (!(other instanceof GCounter)) return this
        other.counters.forEach((value, key) => {
            const current = this.counters.get(key) ?? 0
            this.counters.set(key, Math.max(current, value))
        })
        return this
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

    static fromSerializable(serialized, defaultNodeId ) {
        if (!serialized || typeof serialized !== "object") {
            return new GCounter(defaultNodeId)
        }
        const resolvedNodeId = defaultNodeId ?? serialized.nodeId ?? 0
        const counter = new GCounter(resolvedNodeId)
        counter.counters = new Map()
        const source = serialized.counters ?? {}
        Object.entries(source).forEach(([key, value]) => {
            const parsedKey = Number.isNaN(Number(key)) ? key : Number(key)
            counter.counters.set(parsedKey, value)
        })
        if (!counter.counters.has(resolvedNodeId)) {
            counter.counters.set(resolvedNodeId, counter.counters.get(resolvedNodeId) ?? 0)
        }
        return counter
    }
}