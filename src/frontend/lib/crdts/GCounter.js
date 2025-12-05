export class GCounter {
    constructor(replicaId, counters = null) {
        this.replicaId = replicaId
        this.counters = counters instanceof Map ? new Map(counters) : new Map()
        if (!this.counters.has(replicaId)) {
            this.counters.set(replicaId, 0)
        }
    }

    increment(amount = 1) {
        const steps = Number.isInteger(amount) && amount > 0 ? amount : 1
        const current = this.counters.get(this.replicaId) ?? 0
        this.counters.set(this.replicaId, current + steps)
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

    getReplicaId() {
        return this.replicaId
    }

    toString() {
        return "GCounter{" +
                "counters=" + this.counters +
                '}'
    }

    toSerializable() {
        const counters = {}
        this.counters.forEach((value, key) => {
            counters[key] = value
        })
        return {
            replicaId: this.replicaId,
            counters,
        }
    }

    static fromSerializable(serialized, defaultReplicaId) {
        if (!serialized || typeof serialized !== "object") {
            return new GCounter(defaultReplicaId)
        }
        const resolvedReplicaId = defaultReplicaId ?? serialized.replicaId ?? 0
        const counter = new GCounter(resolvedReplicaId)
        counter.counters = new Map()
        const source = serialized.counters ?? {}
        Object.entries(source).forEach(([key, value]) => {
            const parsedKey = Number.isNaN(Number(key)) ? key : Number(key)
            counter.counters.set(parsedKey, value)
        })
        if (!counter.counters.has(resolvedReplicaId)) {
            counter.counters.set(resolvedReplicaId, counter.counters.get(resolvedReplicaId) ?? 0)
        }
        return counter
    }
}