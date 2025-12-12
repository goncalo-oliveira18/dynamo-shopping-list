import { mkdirSync, writeFileSync } from "node:fs"
import path from "node:path"
import { fileURLToPath } from "node:url"

import { ShoppingList } from "../lib/crdts/ShoppingList"
import { ShoppingListItem } from "../lib/crdts/ShoppingListItem"

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const outputDir = path.resolve(__dirname, "../build/tmp")

const list = new ShoppingList("list1", 0)
const item = new ShoppingListItem(0, ShoppingListItem.ItemType.QUANTITY)
item.incrementTarget(3)
item.incrementAcquired(1)
item.checked.timestamp = 0
item.itemType.timestamp = 0
list.deleted.timestamp = 0
list.getShoppingListItems().add("item1", item)

const json = JSON.stringify(list.toSerializable())
mkdirSync(outputDir, { recursive: true })
writeFileSync(path.join(outputDir, "js-shopping-list.json"), json)
