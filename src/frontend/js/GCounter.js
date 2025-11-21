export class GCounter {
    constructor(nodeId) {
        this.nodeId = nodeId;
        this.counters = new Map();
        this.counters.set(nodeId, 0);
    }

    increment() {
        this.counters.set(this.nodeId, this.counters.get(this.nodeId) + 1);
    }

    increment(amount) {
        this.counters.set(this.nodeId, this.counters.get(this.nodeId) + amount);
    }

    getValue() {
        console.log([...this.counters.values()])
        return [...this.counters.values()].reduce((sum, number) => sum + number);
    }

    merge(other) {
        other.counters.forEach((key, value) => {
            if (this.counters.has(key)) this.counters.set(key, Math.max(this.counters.getOrDefault(key, 0), value));
            else this.counters.set(key, value);
        });
    }

    toString() {
        return "GCounter{" +
                "counters=" + this.counters +
                '}';
    }
}