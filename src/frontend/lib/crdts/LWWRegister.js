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

    toSerializable() {
        return {
            value: this.value,
            timestamp: new Date(this.timestamp).toISOString(),
        }
    }

    static fromSerializable(serialized, defaultValue = false) {
        if (!serialized || typeof serialized !== "object") {
            return new LWWRegister(defaultValue)
        }
        const register = new LWWRegister(serialized.value ?? defaultValue)
        if (serialized.timestamp) {
            register.timestamp = new Date(serialized.timestamp).getTime()
        }
        return register
    }
}