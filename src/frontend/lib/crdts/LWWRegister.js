export class LWWRegister {
    constructor(initialValue, timestamp = Date.now()) {
        this.value = initialValue
        this.timestamp = timestamp
    }

    set(newValue) {
        const now = Date.now()
        if (now >= this.timestamp) {
            this.value = newValue
            this.timestamp = now
        }
    }

    getValue() {
        return this.value
    }

    getTimestamp() {
        return this.timestamp
    }

    merge(other) {
        if (!(other instanceof LWWRegister)) return this
        if (other.timestamp > this.timestamp) {
            this.value = other.value
            this.timestamp = other.timestamp
        }
        return this
    }

    toString() {
        return "LWWRegister{" +
                "value=" + this.value +
                ", timestamp=" + new Date(this.timestamp).toISOString() +
                '}'
    }

    toSerializable() {
        const iso = new Date(this.timestamp).toISOString()
        const normalized = iso.endsWith(".000Z") ? iso.replace(".000Z", "Z") : iso
        return {
            value: this.value,
            timestamp: normalized,
        }
    }

    static fromSerializable(serialized, defaultValue = false) {
        if (!serialized || typeof serialized !== "object") {
            return new LWWRegister(defaultValue)
        }
        const timestamp = serialized.timestamp ? new Date(serialized.timestamp).getTime() : Date.now()
        return new LWWRegister(serialized.value ?? defaultValue, timestamp)
    }
}