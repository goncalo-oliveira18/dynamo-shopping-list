import { describe, it, expect } from "vitest"
import { PNCounter } from "../PNCounter.js"

describe("PNCounter", () => {
    it("tracks positive and negative deltas", () => {
        const pnCounter1 = new PNCounter("Node1")
        const pnCounter2 = new PNCounter("Node2")

        pnCounter1.increment()
        pnCounter1.increment()
        pnCounter1.decrement()

        pnCounter2.increment()
        pnCounter2.decrement()
        pnCounter2.decrement()

        expect(pnCounter1.getValue()).toEqual(1)
        expect(pnCounter2.getValue()).toEqual(-1)

        pnCounter1.merge(pnCounter2)

        expect(pnCounter1.getValue()).toEqual(0)
        expect(pnCounter2.getValue()).toEqual(-1)

        expect(pnCounter1.toSerializable()).toEqual({
            replicaId: "Node1",
            positiveCounter: {
                replicaId: "Node1",
                counters: {
                    Node1: 2,
                    Node2: 1,
                },
            },
            negativeCounter: {
                replicaId: "Node1",
                counters: {
                    Node1: 1,
                    Node2: 2,
                },
            },
        })
    })
})
