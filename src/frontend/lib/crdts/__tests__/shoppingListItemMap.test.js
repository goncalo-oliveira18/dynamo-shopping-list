import { describe, it, expect } from "vitest"
import { ShoppingListItemMap } from "../ShoppingListItemMap.js"
import { ShoppingListItem } from "../ShoppingListItem.js"

const plain = map => Object.fromEntries(
    [...map.entries()].map(([key, item]) => [key, item.getTargetValue()])
)

describe("ShoppingListItemMap", () => {
    it("merges embedded CRDT values additively", () => {
        const map1 = new ShoppingListItemMap(1)
        const map2 = new ShoppingListItemMap(2)

        const item1 = new ShoppingListItem(1)
        item1.incrementTarget(2)
        const item2 = new ShoppingListItem(2)
        item2.incrementTarget(3)

        map1.add("counter", item1)
        map2.add("counter", item2)
        map2.add("other", new ShoppingListItem(2))

        map1.merge(map2)

        expect(plain(map1.getAll())).toEqual({ counter: 5, other: 0 })
        expect(plain(map2.getAll())).toEqual({ counter: 3, other: 0 })

        map1.remove("other")
        expect(map1.get("other")).toBeNull()
    })

    it("serializes and deserializes values", () => {
        const source = new ShoppingListItemMap(7)
        const item = new ShoppingListItem(7)
        item.incrementTarget(10)
        source.add("counter", item)
        const serialized = source.toSerializable()
        const restored = ShoppingListItemMap.fromSerializable(serialized, 7)
        expect(restored.get("counter").getTargetValue()).toEqual(10)
    })
})
