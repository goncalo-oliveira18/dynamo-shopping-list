import { describe, it, expect } from "vitest"
import { LWWRegister } from "../LWWRegister.ts"

describe("LWWRegister", () => {
    it("stores initial value and timestamp", () => {
        const reg = new LWWRegister("hello")
        expect(reg.getValue()).toBe("hello")
        expect(reg.getTimestamp()).toBeGreaterThan(0)
    })

    it("set updates value and timestamp", async () => {
        const reg = new LWWRegister("old")
        const oldTs = reg.getTimestamp()

        await new Promise(resolve => setTimeout(resolve, 5))
        reg.set("new")

        expect(reg.getValue()).toBe("new")
        expect(reg.getTimestamp()).toBeGreaterThan(oldTs)
    })

    it("merge takes newer value", () => {
        const a = new LWWRegister("A")
        const newerTs = a.getTimestamp() + 50
        const b = new LWWRegister("B", newerTs)

        a.merge(b)

        expect(a.getValue()).toBe("B")
        expect(a.getTimestamp()).toBe(newerTs)
    })

    it("merge does not take older value", () => {
        const a = new LWWRegister("A")
        const older = new LWWRegister("B", a.getTimestamp() - 50)
        const before = a.getTimestamp()

        a.merge(older)

        expect(a.getValue()).toBe("A")
        expect(a.getTimestamp()).toBe(before)
    })

    it("merge same timestamp keeps current value", () => {
        const ts = Date.now()
        const a = new LWWRegister("A", ts)
        const b = new LWWRegister("B", ts)

        a.merge(b)

        expect(a.getValue()).toBe("A")
        expect(a.getTimestamp()).toBe(ts)
    })

    it("merge sequence keeps newest across replicas", () => {
        const base = Date.now()
        const reg = new LWWRegister("A", base)
        const older = new LWWRegister("B", base - 10)
        const newer = new LWWRegister("C", base + 20)

        reg.merge(older)
        expect(reg.getValue()).toBe("A")

        reg.merge(newer)
        expect(reg.getValue()).toBe("C")
        expect(reg.getTimestamp()).toBe(base + 20)
    })

    it("merge is idempotent", () => {
        const ts = Date.now()
        const a = new LWWRegister("Value", ts)
        const b = new LWWRegister("Value", ts)

        a.merge(b)
        const afterFirst = a.getTimestamp()
        a.merge(b)

        expect(a.getValue()).toBe("Value")
        expect(a.getTimestamp()).toBe(afterFirst)
    })

    it("toString contains value and timestamp", () => {
        const reg = new LWWRegister(10)
        const str = reg.toString()
        expect(str).toContain("10")
        expect(str).toContain("timestamp")
    })
})
