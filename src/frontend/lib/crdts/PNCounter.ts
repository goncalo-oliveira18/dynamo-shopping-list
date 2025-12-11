import { GCounter } from "./GCounter";

export type SerializedPNCounter = {
	replicaId: number;
	positiveCounter: ReturnType<GCounter["toSerializable"]>;
	negativeCounter: ReturnType<GCounter["toSerializable"]>;
};

export class PNCounter {
	private replicaId: number;
	positiveCounter: GCounter;
	negativeCounter: GCounter;

	constructor(replicaId: number) {
		this.replicaId = replicaId;
		this.positiveCounter = new GCounter(replicaId);
		this.negativeCounter = new GCounter(replicaId);
	}

	increment(amount = 1): void {
		this.positiveCounter.increment(amount);
	}

	decrement(amount = 1): void {
		this.negativeCounter.increment(amount);
	}

	getValue(): number {
		return this.positiveCounter.getValue() - this.negativeCounter.getValue();
	}

	merge(other: PNCounter): this {
		if (!(other instanceof PNCounter)) return this;
		this.positiveCounter.merge(other.positiveCounter);
		this.negativeCounter.merge(other.negativeCounter);
		return this;
	}

	toString(): string {
		return "PNCounter{" +
			"positiveCounter=" + this.positiveCounter.toString() +
			", negativeCounter=" + this.negativeCounter.toString() +
			", value=" + this.getValue() +
			"}";
	}

	toSerializable(): SerializedPNCounter {
		return {
			replicaId: this.replicaId,
			positiveCounter: this.positiveCounter.toSerializable(),
			negativeCounter: this.negativeCounter.toSerializable(),
		};
	}

	static fromSerializable(serialized: unknown, replicaId = 0): PNCounter {
		if (!serialized || typeof serialized !== "object") {
			return new PNCounter(replicaId);
		}
		const { replicaId: incomingReplicaId, positiveCounter, negativeCounter } = serialized as Partial<SerializedPNCounter>;
		const resolvedReplica = incomingReplicaId ?? replicaId;
		const counter = new PNCounter(resolvedReplica);
		counter.positiveCounter = GCounter.fromSerializable(positiveCounter, resolvedReplica);
		counter.negativeCounter = GCounter.fromSerializable(negativeCounter, resolvedReplica);
		return counter;
	}
}

export default PNCounter;
