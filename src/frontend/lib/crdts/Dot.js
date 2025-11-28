export class Dot {
    constructor(versions = null) {
        if (versions instanceof Map) {
            this.versions = new Map(versions)
        } else if (versions && typeof versions === "object") {
            this.versions = new Map(
                Object.entries(versions).map(([key, value]) => [Number(key), Number(value)])
            )
        } else {
            this.versions = new Map()
        }
    }

    getAll() {
        return new Map(this.versions)
    }

    get(replicaId) {
        return this.versions.get(replicaId) ?? null
    }

    increment(replicaId) {
        const next = (this.versions.get(replicaId) ?? 0) + 1
        this.versions.set(replicaId, next)
        return next
    }

    hasSeen(replicaId, counter) {
        return (this.versions.get(replicaId) ?? 0) >= counter
    }

    merge(other) {
        if (!(other instanceof Dot)) return
        other.versions.forEach((value, key) => {
            const current = this.versions.get(key) ?? 0
            this.versions.set(key, Math.max(current, value))
        })
    }

    isConcurrentWith(other) {
        if (!(other instanceof Dot)) return false
        let thisGreater = false
        let otherGreater = false
        for (const id of this.allReplicaIds(other)) {
            const thisValue = this.versions.get(id) ?? 0
            const otherValue = other.versions.get(id) ?? 0
            if (thisValue > otherValue) thisGreater = true
            if (thisValue < otherValue) otherGreater = true
            if (thisGreater && otherGreater) return true
        }
        return false
    }

    isAtLeastAsRecentAs(other) {
        if (!(other instanceof Dot)) return true
        for (const [key, value] of other.versions.entries()) {
            if ((this.versions.get(key) ?? 0) < value) {
                return false
            }
        }
        return true
    }

    allReplicaIds(other) {
        return new Set([...this.versions.keys(), ...other.versions.keys()])
    }

    toString() {
        return "VersionVector" + JSON.stringify(Object.fromEntries(this.versions))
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
        const entries = source instanceof Map
            ? [...source.entries()]
            : Array.isArray(source)
                ? source
                : Object.entries(source).map(([key, value]) => [Number(key), Number(value)])
        return new Dot(new Map(entries))
    }
}