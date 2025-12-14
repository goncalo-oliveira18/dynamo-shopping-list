import { describe, it, expect } from "vitest"
import { AWSet } from "../AWSet.ts"

const first = set => [...set][0]

describe("AWSet", () => {
    it("adds locally and records dot", () => {
        const set = new AWSet(1)

        set.add("apple")

        expect(set.contains("apple")).toBe(true)
        expect(set.getElements().size).toBe(1)
        expect(set.getCausalContext().size).toBe(1)
        expect(first(set.getCausalContext()).seq).toBe(1)
    })

    it("removes element but keeps dot in context", () => {
        const set = new AWSet(1)

        set.add("apple")
        set.remove("apple")

        expect(set.contains("apple")).toBe(false)
        expect(set.getElements().size).toBe(0)
        expect(set.getCausalContext().size).toBe(1)
    })

    it("observed remove wins after merge", () => {
        const s1 = new AWSet(1)
        const s2 = new AWSet(2)

        s1.add("apple")

        s2.merge(s1)
        s2.remove("apple")

        s1.merge(s2)

        expect(s1.contains("apple")).toBe(false)
    })

    it("concurrent remove without seeing add lets add win", () => {
        const s1 = new AWSet(1)
        const s2 = new AWSet(2)

        s1.add("banana")
        s2.remove("banana")

        s1.merge(s2)

        expect(s1.contains("banana")).toBe(true)
    })

    it("concurrent adds keep both dots", () => {
        const s1 = new AWSet(1)
        const s2 = new AWSet(2)

        s1.add("cat")
        s2.add("cat")

        s1.merge(s2)

        expect(s1.contains("cat")).toBe(true)
        expect(s1.getCausalContext().size).toBe(2)
    })

    it("merge preserves elements unknown to other replica", () => {
        const s1 = new AWSet(1)
        const s2 = new AWSet(2)

        s1.add("x")

        s2.merge(s1)

        expect(s2.contains("x")).toBe(true)
    })

    it("merge combines causal contexts", () => {
        const s1 = new AWSet(1)
        const s2 = new AWSet(2)

        s1.add("apple")
        s2.add("banana")

        s1.merge(s2)

        expect(s1.getCausalContext().size).toBe(2)
    })

    it("remove after merge removes all dots for element but keeps context", () => {
        const s1 = new AWSet(1)
        const s2 = new AWSet(2)

        s1.add("mango")
        s2.add("mango")
        s1.merge(s2)

        s1.remove("mango")

        expect(s1.contains("mango")).toBe(false)
        expect(s1.getElements().size).toBe(0)
        expect(s1.getCausalContext().size).toBe(2)
    })

    it("remove after observed add wins across replicas", () => {
        const s1 = new AWSet(1)
        const s2 = new AWSet(2)

        s1.add("zebra")
        s2.merge(s1)
        s2.remove("zebra")

        s1.merge(s2)

        expect(s1.contains("zebra")).toBe(false)
    })

    it("merge is commutative and idempotent", () => {
        const a = new AWSet(1)
        const b = new AWSet(2)

        a.add("apple")
        b.add("banana")

        const mergeAB = new AWSet(1, a.set, a.causalContext)
        mergeAB.merge(b)

        const mergeBA = new AWSet(2, b.set, b.causalContext)
        mergeBA.merge(a)

        expect(mergeAB.getElements()).toEqual(mergeBA.getElements())

        mergeAB.merge(b)
        expect(mergeAB.getElements().size).toBe(2)
    })
})
