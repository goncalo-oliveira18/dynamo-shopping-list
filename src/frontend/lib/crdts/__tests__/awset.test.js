import { describe, it, expect } from "vitest"
import { AWSet } from "../AWSet"

const values = (set) => [...set].sort()

describe("AWSet", () => {
    it("maintains add-wins semantics across replicas", () => {
        const awSet1 = new AWSet(1)
        const awSet2 = new AWSet(2)

        awSet1.add("X")
        awSet1.add("Y")
        awSet2.add("Y")
        awSet2.add("Z")

        awSet1.remove("X")
        awSet2.remove("Y")

        expect(values(awSet1.getElements())).toEqual(["Y"])
        expect(values(awSet2.getElements())).toEqual(["Z"])

        awSet1.merge(awSet2)

        expect(values(awSet1.getElements())).toEqual(["Y", "Z"])
        expect(values(awSet2.getElements())).toEqual(["Z"])

        awSet2.merge(awSet1)

        expect(values(awSet1.getElements())).toEqual(["Y", "Z"])
        expect(values(awSet2.getElements())).toEqual(["Y", "Z"])
    })
})
