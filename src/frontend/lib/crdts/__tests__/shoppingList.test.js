import { describe, it, expect } from "vitest"
import { ShoppingList } from "../ShoppingList.js"
import { ShoppingListItem } from "../ShoppingListItem.js"

describe("ShoppingList", () => {
    it("serializes to JSON shape", () => {
        const list1 = new ShoppingList("list1", 1)
        const item = new ShoppingListItem(1)
        item.incrementTarget(1)
        list1.getShoppingListItems().add("apples", item)

        const json = list1.toSerializable()
        expect(json.id).toBe("list1")
        expect(json.shoppingListItems.keys).toBeDefined()
        expect(json.shoppingListItems.values.apples).toBeDefined()
    })

    it("deserializes from JSON", () => {
        const list1 = new ShoppingList("list1", 1)
        const item = new ShoppingListItem(1)
        item.incrementTarget(1)
        list1.getShoppingListItems().add("milk", item)

        const json = list1.toSerializable()
        const restored = ShoppingList.fromSerializable(json, 1)

        expect(restored.getId()).toBe(list1.getId())
        expect(restored.getShoppingListItems().getKeys().contains("milk")).toBe(true)
    })

    it("serializes then merges from deserialized state", () => {
        const list1 = new ShoppingList("list1", 1)
        const item1 = new ShoppingListItem(1)
        item1.incrementTarget(1)
        list1.getShoppingListItems().add("apples", item1)
        const json1 = list1.toSerializable()

        const list2 = new ShoppingList("list1", 2)
        const item2 = new ShoppingListItem(2)
        item2.incrementTarget(1)
        list2.getShoppingListItems().add("bananas", item2)

        const deserialized = ShoppingList.fromSerializable(json1, 2)
        list2.merge(deserialized)

        expect(list2.getShoppingListItems().getKeys().contains("apples")).toBe(true)
        expect(list2.getShoppingListItems().getKeys().contains("bananas")).toBe(true)
    })

    it("merges empty lists", () => {
        const l1 = new ShoppingList("list1", 1)
        const l2 = new ShoppingList("list1", 2)

        l1.merge(l2)

        expect(l1.getShoppingListItems().getKeys().getElements().size).toBe(0)
    })

    it("merges deleted flag", async () => {
        const list1 = new ShoppingList("list1", 1)
        const list2 = new ShoppingList("list1", 2)
        await new Promise(r => setTimeout(r, 5))
        list2.setDeleted(true)

        list1.merge(list2)

        expect(list1.getDeleted()).toBe(true)
    })

    it("merges concurrent adds", () => {
        const list1 = new ShoppingList("list1", 1)
        const list2 = new ShoppingList("list1", 2)

        list1.getShoppingListItems().add("apples", new ShoppingListItem(1))
        list2.getShoppingListItems().add("bananas", new ShoppingListItem(2))

        list1.merge(list2)

        expect(list1.getShoppingListItems().getKeys().contains("apples")).toBe(true)
        expect(list1.getShoppingListItems().getKeys().contains("bananas")).toBe(true)
    })

    it("merges same item with different quantities", () => {
        const list1 = new ShoppingList("list1", 1)
        const item1 = new ShoppingListItem(1)
        item1.incrementTarget(2)
        list1.getShoppingListItems().add("apples", item1)

        const list2 = new ShoppingList("list1", 2)
        const item2 = new ShoppingListItem(2)
        item2.incrementTarget(1)
        list2.getShoppingListItems().add("apples", item2)

        list1.merge(list2)

        expect(list1.getShoppingListItems().get("apples")).not.toBeNull()
    })

    it("merges multiple rounds across three replicas", () => {
        const list1 = new ShoppingList("list1", 1)
        const list2 = new ShoppingList("list1", 2)
        const list3 = new ShoppingList("list1", 3)

        list1.getShoppingListItems().add("apples", new ShoppingListItem(1))
        list2.getShoppingListItems().add("bananas", new ShoppingListItem(2))
        list3.getShoppingListItems().add("cherries", new ShoppingListItem(3))

        list1.merge(list2)
        list1.merge(list3)

        expect(list1.getShoppingListItems().getKeys().getElements().size).toBe(3)
        expect(list1.getShoppingListItems().getKeys().contains("apples")).toBe(true)
        expect(list1.getShoppingListItems().getKeys().contains("bananas")).toBe(true)
        expect(list1.getShoppingListItems().getKeys().contains("cherries")).toBe(true)
    })

    it("merges with json round trip", () => {
        const list1 = new ShoppingList("list1", 1)
        list1.getShoppingListItems().add("apples", new ShoppingListItem(1))
        const json1 = list1.toSerializable()

        const list2 = new ShoppingList("list1", 2)
        list2.getShoppingListItems().add("bananas", new ShoppingListItem(2))

        const deserialized = ShoppingList.fromSerializable(json1, 2)
        list2.merge(deserialized)
        const json2 = list2.toSerializable()
        const finalList = ShoppingList.fromSerializable(json2, 2)

        expect(finalList.getShoppingListItems().getKeys().contains("apples")).toBe(true)
        expect(finalList.getShoppingListItems().getKeys().contains("bananas")).toBe(true)
    })

    it("merge is idempotent", () => {
        const list1 = new ShoppingList("list1", 1)
        list1.getShoppingListItems().add("apples", new ShoppingListItem(1))

        const list2 = new ShoppingList("list1", 2)

        list1.merge(list2)
        const json1 = list1.toSerializable()
        list1.merge(list2)
        const json2 = list1.toSerializable()

        expect(json1).toEqual(json2)
    })

    it("merges item state across replicas", () => {
        const list1 = new ShoppingList("listA", 1)
        const list2 = new ShoppingList("listA", 2)

        const item = new ShoppingListItem(2, ShoppingListItem.ItemType.QUANTITY)
        item.incrementTarget(2)
        item.incrementAcquired(1)

        list2.getShoppingListItems().add("apple", item)
        list1.merge(list2)

        const merged = list1.getShoppingListItems().get("apple")
        expect(merged).not.toBeNull()
        expect(merged.getTargetValue()).toBe(2)
        expect(merged.getAcquiredValue()).toBe(1)
        expect(merged.getItemTypeValue()).toBe(ShoppingListItem.ItemType.QUANTITY)
    })
})


