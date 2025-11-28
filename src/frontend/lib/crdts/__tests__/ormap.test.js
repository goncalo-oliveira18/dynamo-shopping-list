import { describe, it, expect } from "vitest"
import { ORMap } from "../ORMap.js"

const toPlain = map => Object.fromEntries(
    [...map.entries()].map(([key, set]) => [key, [...set].sort()])
)

describe("ORMap", () => {
    it("merges map entries deterministically", () => {
        const orMap1 = new ORMap(1)
        const orMap2 = new ORMap(2)

        orMap1.add("Key1", "Value1")
        orMap1.add("Key2", "Value2")
        orMap2.add("Key2", "Value3")
        orMap2.add("Key3", "Value4")

        orMap1.remove("Key1", "Value1")
        orMap2.remove("Key2", "Value3")

        expect(toPlain(orMap1.getEntries())).toEqual({ Key2: ["Value2"] })
        expect(toPlain(orMap2.getEntries())).toEqual({ Key3: ["Value4"] })

        orMap1.merge(orMap2)

        expect(toPlain(orMap1.getEntries())).toEqual({ Key2: ["Value2"], Key3: ["Value4"] })
        expect(toPlain(orMap2.getEntries())).toEqual({ Key3: ["Value4"] })
    })
})
