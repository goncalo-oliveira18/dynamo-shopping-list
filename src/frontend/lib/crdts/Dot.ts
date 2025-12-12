export class Dot {
	private readonly replicaId: number;
	private readonly seq: number;

	constructor(replicaId: number, seq: number) {
		this.replicaId = replicaId;
		this.seq = seq;
	}

	getReplicaId(): number {
		return this.replicaId;
	}

	getSeq(): number {
		return this.seq;
	}

	equals(other?: Dot): boolean {
		return !!other && this.replicaId === other.replicaId && this.seq === other.seq;
	}

	toKey(): string {
		return `${this.replicaId}:${this.seq}`;
	}

	static maxSeqForReplica(causalContext: Set<Dot>, replicaId: number): number {
		let max = 0;
		for (const dot of causalContext) {
			if (dot.replicaId === replicaId && dot.seq > max) {
				max = dot.seq;
			}
		}
		return max;
	}

	static next(replicaId: number, causalContext: Set<Dot>): Dot {
		const current = Dot.maxSeqForReplica(causalContext, replicaId);
		return new Dot(replicaId, current + 1);
	}

	toSerializable(): { replicaId: number; seq: number } {
		return { replicaId: this.replicaId, seq: this.seq };
	}

	static fromSerializable(serialized: any): Dot | null {
		if (!serialized || typeof serialized !== "object") return null;
		const { replicaId, seq } = serialized as { replicaId: number; seq: number };
		if (replicaId === undefined || seq === undefined) return null;
		return new Dot(replicaId, seq);
	}
}

export default Dot;
