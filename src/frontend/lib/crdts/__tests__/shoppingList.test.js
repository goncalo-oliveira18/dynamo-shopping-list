import { describe, it, expect } from "vitest"
import { ShoppingList } from "../ShoppingList.js"
import { ShoppingListItem } from "../ShoppingListItem.js"

describe("ShoppingList", () => {
    it("serializes, deserializes, and merges CRDT state", () => {
        const list1 = new ShoppingList("list1", 0)
        const item1 = new ShoppingListItem(0, ShoppingListItem.ItemType.QUANTITY)
        item1.incrementTarget(3)
        list1.getShoppingListItems().add("item1", item1)

        const serialized = list1.toSerializable()
        const deserialized = ShoppingList.fromSerializable(serialized, 0)

        const deserializedValue = deserialized.getShoppingListItems().getValue("item1")
        expect(deserializedValue).toBeTruthy()
        expect(deserializedValue.value.getTarget().getValue()).toEqual(3)

        const list2 = new ShoppingList("list1", 1)
        const item2 = new ShoppingListItem(1, ShoppingListItem.ItemType.QUANTITY)
        item2.incrementTarget(5)
        list2.getShoppingListItems().add("item1", item2)

        const list2ValueBefore = list2.getShoppingListItems().getValue("item1")
        expect(list2ValueBefore.value.getTarget().getValue()).toEqual(5)

        list2.merge(deserialized)

        const mergedValue = list2.getShoppingListItems().getValue("item1")
        expect(mergedValue).toBeTruthy()
        expect(mergedValue.value.getTarget().getValue()).toEqual(8)
    })
})
