export type SerializedLWWRegister<T> = {
	value: T;
	timestamp: string;
};

export class LWWRegister<T> {
	private value: T;
	private timestamp: number;

	constructor(initialValue: T, timestamp: number = Date.now()) {
		this.value = initialValue;
		this.timestamp = timestamp;
	}

	set(newValue: T): void {
		const now = Date.now();
		if (now >= this.timestamp) {
			this.value = newValue;
			this.timestamp = now;
		}
	}

	getValue(): T {
		return this.value;
	}

	getTimestamp(): number {
		return this.timestamp;
	}

	merge(other: LWWRegister<T>): this {
		if (!(other instanceof LWWRegister)) return this;
		if (other.timestamp > this.timestamp) {
			this.value = other.value;
			this.timestamp = other.timestamp;
		}
		return this;
	}

	toString(): string {
		return "LWWRegister{" +
			"value=" + String(this.value) +
			", timestamp=" + new Date(this.timestamp).toISOString() +
			"}";
	}

	toSerializable(): SerializedLWWRegister<T> {
		const iso = new Date(this.timestamp).toISOString();
		const normalized = iso.endsWith(".000Z") ? iso.replace(".000Z", "Z") : iso;
		return { value: this.value, timestamp: normalized };
	}

	static fromSerializable<T>(serialized: unknown, defaultValue: T): LWWRegister<T> {
		if (!serialized || typeof serialized !== "object") {
			return new LWWRegister<T>(defaultValue);
		}

		const { value = defaultValue, timestamp } = serialized as Partial<SerializedLWWRegister<T>>;
		const asMillis = timestamp ? new Date(timestamp).getTime() : Date.now();
		return new LWWRegister<T>(value as T, asMillis);
	}
}

export default LWWRegister;
