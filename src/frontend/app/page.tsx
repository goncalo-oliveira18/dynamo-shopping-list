"use client"

import React, { useMemo, useState } from "react"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card"
import { Trash2, Plus, Minus } from "lucide-react"
import { Checkbox } from "@/components/ui/checkbox"
import { ShoppingList } from "@/lib/crdts/ShoppingList.js"
import { ShoppingListItem } from "@/lib/crdts/ShoppingListItem.js"

interface ShoppingItemView {
  id: string
  name: string
  targetQuantity: number
  acquiredQuantity: number
  checked: boolean
  isSimpleCheckbox: boolean // Derived from CRDT item type
}

const LOCAL_REPLICA_ID = 0

export default function ShoppingListPage() {
  const [shoppingList] = useState(() => new ShoppingList("frontend-list", LOCAL_REPLICA_ID))
  const [version, setVersion] = useState(0)
  const [inputValue, setInputValue] = useState("")
  const [targetQuantity, setTargetQuantity] = useState("1")
  const [formError, setFormError] = useState("")

  const forceRefresh = () => setVersion((prev) => prev + 1)

  const itemsMap = useMemo(() => shoppingList.getShoppingListItems().getAll(), [shoppingList, version])

  const items: ShoppingItemView[] = useMemo(() => {
    return Array.from(itemsMap.entries()).map(([id, item]) => ({
      id,
      name: id,
      targetQuantity: item.getTargetValue(),
      acquiredQuantity: item.getAcquiredValue(),
      checked: item.isCheckedValue(),
      isSimpleCheckbox: item.itemType === ShoppingListItem.ItemType.CHECKBOX,
    }))
  }, [itemsMap])

  const getItem = (id: string) => itemsMap.get(id)

  const handleAddItem = (e: React.FormEvent) => {
    e.preventDefault()
    const trimmed = inputValue.trim()
    if (!trimmed) return

    if (itemsMap.has(trimmed)) {
      setFormError("This item already exists.")
      return
    }

    const parsedTarget = Number.parseInt(targetQuantity, 10)
    const normalizedTarget = Number.isNaN(parsedTarget) ? 1 : Math.max(1, parsedTarget)
    const itemType =
      normalizedTarget === 1 ? ShoppingListItem.ItemType.CHECKBOX : ShoppingListItem.ItemType.QUANTITY
    const newItem = new ShoppingListItem(LOCAL_REPLICA_ID, itemType)
    newItem.incrementTarget(normalizedTarget)

    shoppingList.addItem(trimmed, newItem)

    setInputValue("")
    setTargetQuantity("1")
    setFormError("")
    forceRefresh()
  }

  const handleRemoveItem = (id: string) => {
    shoppingList.removeItem(id)
    forceRefresh()
  }

  const handleIncrement = (id: string) => {
    const item = getItem(id)
    if (!item) return
    if (item.getAcquiredValue() >= item.getTargetValue()) return
    item.incrementAcquired(1)
    forceRefresh()
  }

  const handleDecrement = (id: string) => {
    const item = getItem(id)
    if (!item) return
    if (item.getAcquiredValue() === 0) return
    item.decrementAcquired(1)
    forceRefresh()
  }

  const handleToggleChecked = (id: string, checked: boolean) => {
    const item = getItem(id)
    if (!item) return
    if (checked) {
      item.check()
    } else {
      item.uncheck()
    }
    forceRefresh()
  }

  const handleTargetChange = (id: string, newTarget: number) => {
    if (Number.isNaN(newTarget) || newTarget < 1) return
    const item = getItem(id)
    if (!item) return
    const currentTarget = item.getTargetValue()
    if (newTarget > currentTarget) {
      item.incrementTarget(newTarget - currentTarget)
    } else if (newTarget < currentTarget) {
      item.decrementTarget(currentTarget - newTarget)
    }
    const currentAcquired = item.getAcquiredValue()
    if (currentAcquired > newTarget) {
      item.decrementAcquired(currentAcquired - newTarget)
    }
    forceRefresh()
  }

  return (
    <main className="min-h-screen bg-background p-4 md:p-8">
      <div className="mx-auto max-w-2xl">
        <Card>
          <CardHeader>
            <CardTitle className="text-2xl">Shopping List</CardTitle>
            <CardDescription>Add and manage your shopping items</CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            <form onSubmit={handleAddItem} className="flex gap-2">
              <Input
                type="text"
                placeholder="Enter item name..."
                value={inputValue}
                onChange={(e) => setInputValue(e.target.value)}
                className="flex-1"
              />
              <Input
                type="number"
                placeholder="Target"
                min="1"
                max="999"
                value={targetQuantity}
                onChange={(e) => setTargetQuantity(e.target.value)}
                className="w-24"
              />
              <Button type="submit">Add</Button>
            </form>
            {formError && <p className="text-sm text-destructive">{formError}</p>}

            {items.length === 0 ? (
              <p className="text-center text-muted-foreground py-8">No items yet. Add your first item above!</p>
            ) : (
              <ul className="space-y-2">
                {items.map((item) => (
                  <li key={item.id} className="flex items-center gap-3 p-3 rounded-lg border bg-card">
                    {item.isSimpleCheckbox ? (
                      <>
                        <Checkbox
                          checked={item.checked}
                          onCheckedChange={(checked) => handleToggleChecked(item.id, checked === true)}
                          aria-label={`Mark ${item.name} as complete`}
                        />
                        <span
                          className={`flex-1 ${item.checked ? "line-through text-muted-foreground" : "text-foreground"}`}
                        >
                          {item.name}
                        </span>
                      </>
                    ) : (
                      <>
                        <span className="flex-1 text-foreground">{item.name}</span>
                        <div className="flex items-center gap-2">
                          <Button
                            variant="outline"
                            size="icon"
                            onClick={() => handleDecrement(item.id)}
                            disabled={item.acquiredQuantity === 0}
                            className="h-8 w-8"
                          >
                            <Minus className="h-3 w-3" />
                          </Button>
                          <span className="text-sm font-medium min-w-[3rem] text-center">
                            {item.acquiredQuantity}/{item.targetQuantity}
                          </span>
                          <Button
                            variant="outline"
                            size="icon"
                            onClick={() => handleIncrement(item.id)}
                            disabled={item.acquiredQuantity === item.targetQuantity}
                            className="h-8 w-8"
                          >
                            <Plus className="h-3 w-3" />
                          </Button>
                        </div>
                        <Input
                          type="number"
                          min="1"
                          value={item.targetQuantity}
                          onChange={(e) => handleTargetChange(item.id, Number.parseInt(e.target.value, 10) || 1)}
                          className="w-16 h-8 text-center text-sm"
                          aria-label={`Target quantity for ${item.name}`}
                        />
                      </>
                    )}
                    <Button
                      variant="ghost"
                      size="icon"
                      onClick={() => handleRemoveItem(item.id)}
                      aria-label={`Remove ${item.name}`}
                    >
                      <Trash2 className="h-4 w-4 text-muted-foreground hover:text-destructive" />
                    </Button>
                  </li>
                ))}
              </ul>
            )}

            {items.length > 0 && (
              <p className="text-sm text-muted-foreground text-center pt-2">Total items: {items.length}</p>
            )}
          </CardContent>
        </Card>
      </div>
    </main>
  )
}
