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
}