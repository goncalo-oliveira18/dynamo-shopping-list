export type SerializedGCounter = {
	replicaId: number;
	counters: Record<string, number>;
};

export class GCounter {
	private replicaId: number;
	private counters: Map<number | string, number>;

	constructor(replicaId: number, counters?: Map<number | string, number>) {
		this.replicaId = replicaId;
		this.counters = counters instanceof Map ? new Map(counters) : new Map();
		if (!this.counters.has(replicaId)) {
			this.counters.set(replicaId, 0);
		}
	}

	increment(amount = 1): void {
		const steps = Number.isInteger(amount) && amount > 0 ? amount : 1;
		const current = this.counters.get(this.replicaId) ?? 0;
		this.counters.set(this.replicaId, current + steps);
	}

	getValue(): number {
		let total = 0;
		for (const value of this.counters.values()) {
			total += value;
		}
		return total;
	}

	merge(other: GCounter): this {
		if (!(other instanceof GCounter)) return this;
		for (const [key, value] of other.counters.entries()) {
			const current = this.counters.get(key) ?? 0;
			this.counters.set(key, Math.max(current, value));
		}
		return this;
	}

	getReplicaId(): number {
		return this.replicaId;
	}

	toString(): string {
		return "GCounter{" +
			"counters=" + JSON.stringify(Object.fromEntries(this.counters)) +
			"}";
	}

	toSerializable(): SerializedGCounter {
		const counters: Record<string, number> = {};
		this.counters.forEach((value, key) => {
			counters[String(key)] = value;
		});
		return { replicaId: this.replicaId, counters };
	}

	static fromSerializable(serialized: unknown, defaultReplicaId?: number): GCounter {
		if (!serialized || typeof serialized !== "object") {
			return new GCounter(defaultReplicaId ?? 0);
		}
		const { replicaId, counters = {} } = serialized as Partial<SerializedGCounter>;
		const resolvedReplicaId = defaultReplicaId ?? replicaId ?? 0;
		const counter = new GCounter(resolvedReplicaId);
		counter.counters = new Map();
		Object.entries(counters).forEach(([key, value]) => {
			const parsedKey = Number.isNaN(Number(key)) ? key : Number(key);
			counter.counters.set(parsedKey, value);
		});
		if (!counter.counters.has(resolvedReplicaId)) {
			counter.counters.set(resolvedReplicaId, counter.counters.get(resolvedReplicaId) ?? 0);
		}
		return counter;
	}
}

export default GCounter;
