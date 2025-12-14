import { describe, it, expect } from "vitest"
import { ShoppingListItem } from "../ShoppingListItem.js"

const sleep = ms => new Promise(resolve => setTimeout(resolve, ms))

describe("ShoppingListItem", () => {
    it("initializes counters and flags", () => {
        const item = new ShoppingListItem(1, ShoppingListItem.ItemType.CHECKBOX)
        expect(item.getTargetValue()).toBe(0)
        expect(item.getAcquiredValue()).toBe(0)
        expect(item.isCheckedValue()).toBe(false)
        expect(item.getItemTypeValue()).toBe(ShoppingListItem.ItemType.CHECKBOX)
    })

    it("increments target", () => {
        const item = new ShoppingListItem(1, ShoppingListItem.ItemType.QUANTITY)
        item.incrementTarget()
        item.incrementTarget()
        expect(item.getTargetValue()).toBe(2)
    })

    it("increments and decrements acquired", () => {
        const item = new ShoppingListItem(1, ShoppingListItem.ItemType.QUANTITY)
        item.incrementAcquired()
        item.incrementAcquired()
        item.decrementAcquired()
        expect(item.getAcquiredValue()).toBe(1)
    })

    it("checks and unchecks with LWW semantics", async () => {
        const item = new ShoppingListItem(1, ShoppingListItem.ItemType.CHECKBOX)
        item.check()
        expect(item.isCheckedValue()).toBe(true)
        await sleep(5)
        item.uncheck()
        expect(item.isCheckedValue()).toBe(false)
    })

    it("merges item type by timestamp", async () => {
        const item = new ShoppingListItem(1, ShoppingListItem.ItemType.QUANTITY)
        await sleep(5)
        const later = new ShoppingListItem(1, ShoppingListItem.ItemType.CHECKBOX)
        item.getItemType().merge(later.getItemType())
        expect(item.getItemTypeValue()).toBe(ShoppingListItem.ItemType.CHECKBOX)
    })

    it("merges counters independently", () => {
        const i1 = new ShoppingListItem(1, ShoppingListItem.ItemType.QUANTITY)
        const i2 = new ShoppingListItem(2, ShoppingListItem.ItemType.QUANTITY)

        i1.incrementTarget()
        i1.incrementTarget()

        i2.incrementTarget()
        i2.decrementTarget()

        i1.merge(i2)

        expect(i1.getTargetValue()).toBe(2)
        expect(i2.getTargetValue()).toBe(0)
    })

    it("merge prefers newer check state", async () => {
        const i1 = new ShoppingListItem(1, ShoppingListItem.ItemType.CHECKBOX)
        const i2 = new ShoppingListItem(2, ShoppingListItem.ItemType.CHECKBOX)

        i1.check()
        await sleep(5)
        i2.uncheck()

        i1.merge(i2)

        expect(i1.isCheckedValue()).toBe(false)
    })

    it("merge preserves independent fields", () => {
        const i1 = new ShoppingListItem(1, ShoppingListItem.ItemType.QUANTITY)
        const i2 = new ShoppingListItem(2, ShoppingListItem.ItemType.QUANTITY)

        i1.incrementTarget()
        i2.incrementAcquired()

        i1.merge(i2)

        expect(i1.getTargetValue()).toBe(1)
        expect(i1.getAcquiredValue()).toBe(1)
    })

    it("merge does not mutate other replica", () => {
        const i1 = new ShoppingListItem(1, ShoppingListItem.ItemType.CHECKBOX)
        const i2 = new ShoppingListItem(2, ShoppingListItem.ItemType.CHECKBOX)

        i1.incrementTarget()
        i2.incrementTarget()
        i2.incrementTarget()

        i1.merge(i2)

        expect(i2.getTargetValue()).toBe(2)
    })
})
