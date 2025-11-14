export class LWWRegister {
    constructor(initialValue) {
        this.value = initialValue;
        this.timestamp = Date.now();
    }

    set(newValue) {
        const now = Date.now();
        if (now > this.timestamp) {
            this.value = newValue;
            this.timestamp = now;
        }
    }

    getValue() {
        return this.value;
    }

    merge(other) {
        if (other.timestamp > this.timestamp) {
            this.value = other.value;
            this.timestamp = other.timestamp;
        }
    }

    toString() {
        return "LWWRegister{" +
                "value=" + this.value +
                ", timestamp=" + this.timestamp +
                '}';
    }
}