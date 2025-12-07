import { describe, it, expect } from "vitest"
import { AWSet } from "../AWSet.js"

describe("AWSet", () => {
    it("remove after add observed - remove wins", () => {
        const s1 = new AWSet(1)
        const s2 = new AWSet(2)

        // s1 adds
        s1.add("apple")

        // s2 merges => sees add
        s2.merge(s1)
        expect(s2.contains("apple")).toBe(true)

        // s2 removes after seeing add
        s2.remove("apple")

        // Merge back: remove MUST win
        s1.merge(s2)

        expect(s1.contains("apple")).toBe(false)
    })
})
