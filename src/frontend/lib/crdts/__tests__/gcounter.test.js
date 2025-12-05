import { describe, it, expect } from "vitest"
import { GCounter } from "../GCounter.js"

describe("GCounter", () => {
    it("sums values across replicas", () => {
        const counter1 = new GCounter("Node1")
        const counter2 = new GCounter("Node2")

        counter1.increment()
        counter1.increment()
        counter2.increment()

        expect(counter1.getValue()).toEqual(2)
        expect(counter2.getValue()).toEqual(1)

        counter1.merge(counter2)

        expect(counter1.getValue()).toEqual(3)
        expect(counter2.getValue()).toEqual(1)

        expect(counter1.toSerializable()).toEqual({
            replicaId: "Node1",
            counters: {
                Node1: 2,
                Node2: 1,
            },
        })
    })
})
