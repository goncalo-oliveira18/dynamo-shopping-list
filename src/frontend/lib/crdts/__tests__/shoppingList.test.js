import { describe, it, expect } from "vitest"
import { ShoppingList } from "../ShoppingList.js"
import { ShoppingListItem } from "../ShoppingListItem.js"

describe("ShoppingList", () => {
    it("serializes, deserializes, and merges CRDT state", () => {
        console.log("unc estou aqui")
        const list1 = new ShoppingList("list1", 0) //lista 1 replica 0
        const item1 = new ShoppingListItem(0, ShoppingListItem.ItemType.QUANTITY)
        item1.incrementTarget(3)
        list1.getShoppingListItems().add("item1", item1)

        const serialized = list1.toSerializable()
        const deserialized = ShoppingList.fromSerializable(serialized, 0)

        const restoredItem = deserialized.getShoppingListItems().get("item1")
        expect(restoredItem).toBeTruthy()
        expect(restoredItem.getTargetValue()).toEqual(3)

        const list2 = new ShoppingList("list1", 1) //lista 1 replica 1
        list2.merge(deserialized)
        console.log(list2.getShoppingListItems().getValues().get("item1").getTargetValue())
        
    })
})


