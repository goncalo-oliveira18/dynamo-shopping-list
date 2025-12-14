import { describe, it, expect } from "vitest"
import { GCounter } from "../GCounter.ts"

describe("GCounter", () => {
    it("increments locally", () => {
        const counter = new GCounter(1)
        counter.increment()
        counter.increment()
        counter.increment()

        expect(counter.getValue()).toBe(3)
        expect(counter.counters.get(1)).toBe(3)
    })

    it("merges and sums totals", () => {
        const c1 = new GCounter(1)
        const c2 = new GCounter(2)

        c1.increment(); c1.increment()
        c2.increment()

        c1.merge(c2)

        expect(c1.getValue()).toBe(3)
        expect(c2.getValue()).toBe(1)
    })

    it("keeps max per replica on merge", () => {
        const a = new GCounter(1)
        const remoteMap = new Map([[1, 5]])
        const b = new GCounter(1, remoteMap)

        a.increment()

        a.merge(b)

        expect(a.getValue()).toBe(5)
    })

    it("adds missing replica entries when merging", () => {
        const a = new GCounter(1)
        const b = new GCounter(2)

        b.increment(); b.increment()

        a.merge(b)

        expect(a.counters.has(2)).toBe(true)
        expect(a.counters.get(2)).toBe(2)
    })

    it("is idempotent", () => {
        const a = new GCounter(1)
        const b = new GCounter(2)

        a.increment()
        b.increment(); b.increment()

        a.merge(b)
        const value1 = a.getValue()
        a.merge(b)
        const value2 = a.getValue()

        expect(value1).toBe(value2)
    })

    it("is commutative", () => {
        const a = new GCounter(1)
        const b = new GCounter(2)

        a.increment()
        b.increment(); b.increment()

        const mergeAB = new GCounter(1, a.counters)
        mergeAB.merge(b)

        const mergeBA = new GCounter(2, b.counters)
        mergeBA.merge(a)

        expect(mergeAB.getValue()).toBe(mergeBA.getValue())
    })

    it("is associative", () => {
        const a = new GCounter(1)
        const b = new GCounter(2)
        const c = new GCounter(3)

        a.increment()
        b.increment(); b.increment()
        c.increment(); c.increment(); c.increment()

        const left = new GCounter(1, a.counters)
        left.merge(b)
        left.merge(c)

        const mid = new GCounter(2, b.counters)
        mid.merge(c)
        const right = new GCounter(1, a.counters)
        right.merge(mid)

        expect(left.getValue()).toBe(right.getValue())
    })

    it("keeps independent copies isolated", () => {
        const original = new GCounter(1)
        original.increment(); original.increment()

        const copy = new GCounter(1, original.counters)
        copy.increment()

        expect(original.getValue()).toBe(2)
        expect(copy.getValue()).toBe(3)
    })

    it("does not overwrite higher values with zero", () => {
        const remote = new GCounter(1, new Map([[1, 0]]))
        const local = new GCounter(1)
        local.increment()

        local.merge(remote)

        expect(local.getValue()).toBe(1)
    })

    it("merges multiple replicas", () => {
        const a = new GCounter(1)
        const b = new GCounter(2)
        const c = new GCounter(3)

        a.increment()
        b.increment(); b.increment()
        c.increment(); c.increment(); c.increment()

        a.merge(b)
        a.merge(c)

        expect(a.getValue()).toBe(6)
        expect(a.counters.size).toBe(3)
    })
})
