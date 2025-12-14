import { describe, it, expect } from "vitest"
import { ShoppingListItemMap } from "../ShoppingListItemMap.js"
import { ShoppingListItem } from "../ShoppingListItem.js"

describe("ShoppingListItemMap", () => {
    const plain = map => Object.fromEntries(
        [...map.entries()].map(([key, item]) => [key, item.getTargetValue()])
    )

    it("adds and retrieves keys", () => {
        const map = new ShoppingListItemMap(1)
        const item = new ShoppingListItem(1, ShoppingListItem.ItemType.QUANTITY)

        map.add("apple", item)

        expect(map.getKeys().contains("apple")).toBe(true)
        expect(map.get("apple")).toBe(item)
    })

    it("removes keys", () => {
        const map = new ShoppingListItemMap(1)
        map.add("apple", new ShoppingListItem(1))

        map.remove("apple")

        expect(map.getKeys().contains("apple")).toBe(false)
        expect(map.get("apple")).toBeNull()
    })

    it("ignores removal of non-existent keys", () => {
        const map = new ShoppingListItemMap(1)
        map.remove("missing")
        expect(map.getKeys().getElements().size).toBe(0)
    })

    it("merges disjoint keys", () => {
        const map1 = new ShoppingListItemMap(1)
        const map2 = new ShoppingListItemMap(2)

        const item1 = new ShoppingListItem(1)
        item1.incrementTarget(1)
        const item2 = new ShoppingListItem(2)
        item2.incrementTarget(2)

        map1.add("apple", item1)
        map2.add("banana", item2)

        map1.merge(map2)

        expect(map1.getKeys().contains("apple")).toBe(true)
        expect(map1.getKeys().contains("banana")).toBe(true)
        expect(map1.get("apple").getTargetValue()).toBe(1)
        expect(map1.get("banana").getTargetValue()).toBe(2)
    })

    it("merges overlapping keys by combining counters", () => {
        const map1 = new ShoppingListItemMap(1)
        const map2 = new ShoppingListItemMap(2)

        const item1a = new ShoppingListItem(1)
        item1a.incrementTarget(1)

        const item2a = new ShoppingListItem(2)
        item2a.incrementTarget(2)

        map1.add("apple", item1a)
        map2.add("apple", item2a)

        map1.merge(map2)

        const mergedValue = map1.get("apple").getTargetValue()
        expect(mergedValue).toBeGreaterThanOrEqual(2)
    })

    it("removes keys when both replicas removed", () => {
        const map1 = new ShoppingListItemMap(1)
        const map2 = new ShoppingListItemMap(2)

        const item1 = new ShoppingListItem(1)
        const item2 = new ShoppingListItem(2)

        map1.add("apple", item1)
        map2.add("apple", item2)

        map1.remove("apple")
        map2.remove("apple")

        map1.merge(map2)

        expect(map1.getKeys().contains("apple")).toBe(false)
        expect(map1.get("apple")).toBeNull()
    })

    it("propagates replicaId to underlying structures", () => {
        const map = new ShoppingListItemMap(1)
        expect(map.getReplicaId()).toBe(1)
        map.setReplicaId(42)
        expect(map.getReplicaId()).toBe(42)
        expect(map.getKeys().getReplicaId()).toBe(42)
    })

    it("creates local replica items when merging missing values", () => {
        const local = new ShoppingListItemMap(1)
        const remote = new ShoppingListItemMap(2)
        const item = new ShoppingListItem(2, ShoppingListItem.ItemType.QUANTITY)
        item.incrementTarget(1)
        item.incrementAcquired(1)

        remote.add("apple", item)

        local.merge(remote)

        const merged = local.get("apple")
        expect(merged).not.toBeNull()
        expect(merged.getReplicaId()).toBe(1)
        expect(merged.getTargetValue()).toBe(1)
        expect(merged.getAcquiredValue()).toBe(1)
    })

    it("serializes and deserializes", () => {
        const source = new ShoppingListItemMap(7)
        const item = new ShoppingListItem(7)
        item.incrementTarget(10)
        source.add("counter", item)

        const serialized = source.toSerializable()
        const restored = ShoppingListItemMap.fromSerializable(serialized, 7)

        expect(restored.get("counter").getTargetValue()).toBe(10)
    })
})
