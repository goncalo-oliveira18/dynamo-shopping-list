import { describe, it, expect } from "vitest"
import { AWMap } from "../AWMap.js"

class MergeableNumber {
    constructor(value) {
        this.value = value
    }

    merge(other) {
        this.value += other.value
    }

    toSerializable() {
        return { value: this.value }
    }

    static fromSerializable(payload) {
        return new MergeableNumber(payload.value)
    }
}

describe("AWMap", () => {
    it("merges embedded CRDT values additively", () => {
        const map1 = new AWMap(1)
        const map2 = new AWMap(2)

        map1.add("counter", new MergeableNumber(2))
        map2.add("counter", new MergeableNumber(3))
        map2.add("other", new MergeableNumber(5))

        map1.merge(map2)

        expect(map1.getValue("counter").value.value).toEqual(5)
        expect(map1.getValue("other").value.value).toEqual(5)
        expect(map2.getValue("counter").value.value).toEqual(3)

        map1.remove("other")
        expect(map1.getValue("other")).toBeNull()
    })

    it("serializes and deserializes values", () => {
        const source = new AWMap(7)
        source.add("counter", new MergeableNumber(10))
        const serialized = source.toSerializable(value => value.toSerializable())
        const restored = AWMap.fromSerializable(serialized, {
            replicaId: 7,
            valueDeserializer: payload => MergeableNumber.fromSerializable(payload),
        })
        expect(restored.getValue("counter").value.value).toEqual(10)
    })
})
