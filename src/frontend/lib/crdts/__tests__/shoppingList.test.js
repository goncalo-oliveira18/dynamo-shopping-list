import { describe, it, expect } from "vitest"
import { ShoppingList } from "../ShoppingList"
import { ShoppingListItem, ItemType } from "../ShoppingListItem"

describe("ShoppingList", () => {
    it("serializes, deserializes, and merges CRDT state", () => {
        const list1 = new ShoppingList("list1", 0)
        const item1 = new ShoppingListItem(0, ItemType.QUANTITY)
        item1.incrementTarget(3)
        list1.getShoppingListItems().add("item1", item1)

        const serialized = list1.toSerializable()
        const deserialized = ShoppingList.fromSerializable(serialized, 0)

        const deserializedItem = deserialized.getShoppingListItems().get("item1")
        expect(deserializedItem).toBeTruthy()
        expect(deserializedItem?.getTargetValue()).toEqual(3)

        const list2 = new ShoppingList("list1", 1)
        const item2 = new ShoppingListItem(1, ItemType.QUANTITY)
        item2.incrementTarget(5)
        list2.getShoppingListItems().add("item1", item2)

        const list2ValueBefore = list2.getShoppingListItems().get("item1")
        expect(list2ValueBefore?.getTargetValue()).toEqual(5)

        list2.merge(deserialized)

        const mergedValue = list2.getShoppingListItems().get("item1")
        expect(mergedValue).toBeTruthy()
        expect(mergedValue?.getTargetValue()).toEqual(8)
    })
})
