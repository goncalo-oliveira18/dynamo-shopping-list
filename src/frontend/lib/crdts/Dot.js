export class Dot {
    constructor(replicaId, seq) {
        this.replicaId = replicaId
        this.seq = seq
    }

    equals(other) {
        return other instanceof Dot &&
            other.replicaId === this.replicaId &&
            other.seq === this.seq
    }

    toKey() {
        return `${this.replicaId}:${this.seq}`
    }

    static maxSeqForReplica(causalContext, replicaId) {
        let max = 0
        for (const dot of causalContext) {
            if (dot.replicaId === replicaId && dot.seq > max) {
                max = dot.seq
            }
        }
        return max
    }

    static next(replicaId, causalContext) {
        const current = Dot.maxSeqForReplica(causalContext, replicaId)
        return new Dot(replicaId, current + 1)
    }

    toSerializable() {
        return { replicaId: this.replicaId, seq: this.seq }
    }

    static fromSerializable(serialized) {
        if (!serialized || typeof serialized !== "object") {
            return null
        }
        return new Dot(serialized.replicaId, serialized.seq)
    }
}