import { describe, it, expect } from "vitest"
import { LWWRegister } from "../LWWRegister.js"

describe("LWWRegister", () => {
    it("keeps the newest write", async () => {
        const register1 = new LWWRegister("InitialValue1")
        const register2 = new LWWRegister("InitialValue2")

        expect(register1.getValue()).toEqual("InitialValue1")
        expect(register2.getValue()).toEqual("InitialValue2")

        register1.set("UpdatedValue1")
        await new Promise(resolve => setTimeout(resolve, 5))
        register2.set("UpdatedValue2")

        expect(register1.getValue()).toEqual("UpdatedValue1")
        expect(register2.getValue()).toEqual("UpdatedValue2")

        register1.merge(register2)

        expect(register1.getValue()).toEqual("UpdatedValue2")
        expect(register2.getValue()).toEqual("UpdatedValue2")
        expect(register1.getTimestamp()).toBeGreaterThanOrEqual(register2.getTimestamp())
    })
})
