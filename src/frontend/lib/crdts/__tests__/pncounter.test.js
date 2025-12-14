import { describe, it, expect } from "vitest"
import { PNCounter } from "../PNCounter.js"

describe("PNCounter", () => {
    it("increments and decrements", () => {
        const c = new PNCounter(1)
        c.increment(); c.increment(); c.decrement()
        expect(c.getValue()).toBe(1)
    })

    it("merges simple positive and negative counters", () => {
        const c1 = new PNCounter(1)
        const c2 = new PNCounter(2)

        c1.increment(); c1.increment()
        c2.increment(); c2.decrement()

        c1.merge(c2)

        expect(c1.getValue()).toBe(2)
        expect(c2.getValue()).toBe(0)
    })

    it("converges after mutual merges", () => {
        const a = new PNCounter(1)
        const b = new PNCounter(2)

        a.increment()
        b.decrement()

        a.merge(b)
        b.merge(a)

        expect(a.getValue()).toBe(b.getValue())
    })

    it("is commutative", () => {
        const a = new PNCounter(1)
        const b = new PNCounter(2)

        a.increment()
        b.decrement()

        const c1 = new PNCounter(3)
        c1.merge(a)
        c1.merge(b)

        const c2 = new PNCounter(4)
        c2.merge(b)
        c2.merge(a)

        expect(c1.getValue()).toBe(c2.getValue())
    })

    it("is associative", () => {
        const a = new PNCounter(1)
        const b = new PNCounter(2)
        const c = new PNCounter(3)

        a.increment()
        b.increment()
        c.decrement()

        const left = new PNCounter(10)
        left.merge(a)
        left.merge(b)
        left.merge(c)

        const right = new PNCounter(11)
        right.merge(b)
        right.merge(c)
        right.merge(a)

        expect(left.getValue()).toBe(right.getValue())
    })

    it("is idempotent", () => {
        const c1 = new PNCounter(1)
        const c2 = new PNCounter(2)

        c1.increment()
        c2.increment(); c2.increment()

        c1.merge(c2)
        const once = c1.getValue()
        c1.merge(c2)
        const twice = c1.getValue()

        expect(once).toBe(twice)
    })

    it("aggregates multiple replicas", () => {
        const c1 = new PNCounter(1)
        const c2 = new PNCounter(2)
        const c3 = new PNCounter(3)

        c1.increment()
        c2.increment(); c2.increment()
        c3.decrement()

        c1.merge(c2)
        c1.merge(c3)

        expect(c1.getValue()).toBe(2)
    })

    it("can be negative", () => {
        const c = new PNCounter(1)
        c.decrement(); c.decrement(); c.increment()
        expect(c.getValue()).toBe(-1)
    })

    it("does not mutate source when merging", () => {
        const a = new PNCounter(1)
        const b = new PNCounter(2)

        a.increment()
        b.increment(); b.increment()

        const before = b.getValue()
        a.merge(b)

        expect(b.getValue()).toBe(before)
    })

})
