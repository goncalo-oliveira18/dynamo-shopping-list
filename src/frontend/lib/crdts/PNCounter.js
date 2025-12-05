import { GCounter } from "./GCounter.js"

export class PNCounter {
    constructor(replicaId) {
        this.replicaId = replicaId
        this.positiveCounter = new GCounter(replicaId)
        this.negativeCounter = new GCounter(replicaId)
    }

    increment(amount = 1) {
        this.positiveCounter.increment(amount)
    }

    decrement(amount = 1) {
        this.negativeCounter.increment(amount)
    }

    getValue() {
        return this.positiveCounter.getValue() - this.negativeCounter.getValue()
    }

    merge(other) {
        if (!(other instanceof PNCounter)) return this
        this.positiveCounter.merge(other.positiveCounter)
        this.negativeCounter.merge(other.negativeCounter)
        return this
    }

    toString() {
        return "PNCounter{" +
                "positiveCounter=" + this.positiveCounter +
                ", negativeCounter=" + this.negativeCounter +
                ", value=" + this.getValue() +
                '}';
    }

    toSerializable() {
        return {
            replicaId: this.replicaId,
            positiveCounter: this.positiveCounter.toSerializable(),
            negativeCounter: this.negativeCounter.toSerializable(),
        }
    }

    static fromSerializable(serialized, replicaId = 0) {
        if (!serialized || typeof serialized !== "object") {
            return new PNCounter(replicaId)
        }
        const resolvedReplica = serialized.replicaId ?? replicaId
        const counter = new PNCounter(resolvedReplica)
        counter.positiveCounter = GCounter.fromSerializable(serialized.positiveCounter, resolvedReplica)
        counter.negativeCounter = GCounter.fromSerializable(serialized.negativeCounter, resolvedReplica)
        return counter
    }
}