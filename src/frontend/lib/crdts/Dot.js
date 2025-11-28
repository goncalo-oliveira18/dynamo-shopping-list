export class Dot {
    constructor(versions=null) {
        if (versions !== null) {
            this.versions = versions;
        }
        else this.versions = new Map();
    }

    getAll() {
        return this.versions;
    }

    get(replicaId) {
        return this.versions.get(replicaId);
    }

    increment(replicaId) {
        let next;
        if (this.versions.has(replicaId)) next = this.versions.get(replicaId) + 1;
        else next = 0;
        this.versions.set(replicaId, next);
        return next;
    }

    hasSeen(replicaId, counter) {
        return this.versions.has(replicaId) && this.versions.get(replicaId) >= counter;
    }

    merge(other) {
        for (const [key, value] of other.versions.entries()) {
            if (this.versions.has(key)) {
                this.versions.set(key, Math.max(this.versions.get(key), value));
            } else {
                this.versions.set(key, value);
            }
        }
    }

    isConcurrentWith(other) {
        let thisGreater = false;
        let otherGreater = false;

        for (const id of allReplicaIds(other)) {
            const thisValue = versions.get(id);
            const otherValue = other.versions.get(id);

            if (thisValue !== undefined) {
                if (otherValue !== undefined) {
                    if (thisValue > otherValue) thisGreater = true;
                    if (thisValue < otherValue) otherGreater = true;
                }
                else thisGreater = true;
            }
            else otherGreater = true;

            if (thisGreater && otherGreater) return true;
        }
        return false;
    }

    isAtLeastAsRecentAs(other) {
        for (const [key, value] of other.versions.entries()) {
            if (this.versions.has(key) && this.versions.get(key) < value) {
                return false;
            }
        }
        return true;
    }

    allReplicaIds(other) {
        let all = new Map([...this.versions, ...other])
        return all.keys();
    }

    toString() {
        return "VersionVector" + this.versions;
    }

    toSerializable() {
        const versions = {}
        this.versions.forEach((value, key) => {
            versions[key] = value
        })
        return { versions }
    }

    static fromSerializable(serialized) {
        if (!serialized || typeof serialized !== "object") {
            return new Dot()
        }
        const source = serialized.versions ?? serialized.getAll?.() ?? {}
        const entries = Array.isArray(source)
            ? source
            : Object.entries(source).map(([key, value]) => [Number(key), value])
        return new Dot(new Map(entries))
    }
}