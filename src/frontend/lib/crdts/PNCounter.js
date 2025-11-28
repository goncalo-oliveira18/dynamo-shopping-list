import { GCounter } from "./GCounter.js"

export class PNCounter {
    constructor(nodeId) {
        this.positiveCounter = new GCounter(nodeId);
        this.negativeCounter = new GCounter(nodeId);
    }

    /*
    increment() {
        this.positiveCounter.increment();
    }
    */

    increment(amount) {
        this.positiveCounter.increment(amount);
    }

    /*
    decrement() {
        this.negativeCounter.increment();
    }
    */

    decrement(amount) {
        this.negativeCounter.increment(amount);
    }

    getValue() {
        return this.positiveCounter.getValue() - this.negativeCounter.getValue();
    }

    merge(other) {
        this.positiveCounter.merge(other.positiveCounter);
        this.negativeCounter.merge(other.negativeCounter);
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
            positiveCounter: this.positiveCounter.toSerializable(),
            negativeCounter: this.negativeCounter.toSerializable(),
        }
    }

    static fromSerializable(serialized, nodeId = 0) {
        if (!serialized || typeof serialized !== "object") {
            return new PNCounter(nodeId)
        }
        const counter = new PNCounter(nodeId)
        counter.positiveCounter = GCounter.fromSerializable(serialized.positiveCounter, nodeId)
        counter.negativeCounter = GCounter.fromSerializable(serialized.negativeCounter, nodeId)
        return counter
    }
}