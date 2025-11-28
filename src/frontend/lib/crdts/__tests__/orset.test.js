import { describe, it, expect } from "vitest"
import { ORSet } from "../ORSet.js"

const values = set => [...set].sort()

describe("ORSet", () => {
    it("tracks observed-remove semantics", () => {
        const orSet1 = new ORSet(1)
        const orSet2 = new ORSet(2)

        orSet1.add("A")
        orSet1.add("B")
        orSet2.add("B")
        orSet2.add("C")

        orSet1.remove("A")
        orSet2.remove("B")

        expect(values(orSet1.getValues())).toEqual(["B"])
        expect(values(orSet2.getValues())).toEqual(["C"])

        orSet1.merge(orSet2)

        expect(values(orSet1.getValues())).toEqual(["B", "C"])
        expect(values(orSet2.getValues())).toEqual(["C"])
    })
})
