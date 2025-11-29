"use client"

import React, { useCallback, useEffect, useMemo, useState } from "react"
import { useParams, useRouter } from "next/navigation"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card"
import { Trash2, Plus, Minus } from "lucide-react"
import { Checkbox } from "@/components/ui/checkbox"
import { ShoppingListItem } from "@/lib/crdts/ShoppingListItem.js"
import { useShoppingList } from "@/hooks/useCRDT"
import { useReplicaId } from "@/hooks/useReplicaId"

interface ShoppingItemView {
  id: string
  name: string
  targetQuantity: number
  acquiredQuantity: number
  checked: boolean
  isSimpleCheckbox: boolean // Derived from CRDT item type
}

const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i

export default function ShoppingListPage() {
  const params = useParams<{ id?: string }>()
  const router = useRouter()
  const [listId, setListId] = useState<string | null>(null)
  const [inputValue, setInputValue] = useState("")
  const [targetQuantity, setTargetQuantity] = useState("1")
  const [formError, setFormError] = useState("")
  const replicaId = useReplicaId()

  const rawId = typeof params?.id === "string" ? params.id : Array.isArray(params?.id) ? params?.id[0] : undefined

  useEffect(() => {
    if (!rawId || !UUID_REGEX.test(rawId)) {
      router.replace(`/lists/${crypto.randomUUID()}`)
      return
    }
    setListId(rawId)
  }, [rawId, router])

  const { list, updateList } = useShoppingList(listId ?? "", replicaId)

  const itemsMap = useMemo(() => {
    if (!list) {
      return new Map<string, ShoppingListItem>()
    }
    return list.getShoppingListItems().getAll()
  }, [list])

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

  const mutateItem = useCallback(
    (id: string, mutator: (item: ShoppingListItem) => void) => {
      updateList((draft) => {
        const item = draft.getShoppingListItems().getAll().get(id)
        if (!item) return
        mutator(item)
      })
    },
    [updateList],
  )

  const handleAddItem = (e: React.FormEvent) => {
    e.preventDefault()
    const trimmed = inputValue.trim()
    if (!trimmed || !listId) return

    if (itemsMap.has(trimmed)) {
      setFormError("This item already exists.")
      return
    }

    const parsedTarget = Number.parseInt(targetQuantity, 10)
    const normalizedTarget = Number.isNaN(parsedTarget) ? 1 : Math.max(1, parsedTarget)
    const itemType =
      normalizedTarget === 1 ? ShoppingListItem.ItemType.CHECKBOX : ShoppingListItem.ItemType.QUANTITY
    updateList((draft) => {
      const newItem = new ShoppingListItem(replicaId, itemType)
      newItem.incrementTarget(normalizedTarget)
      draft.addItem(trimmed, newItem)
    })

    setInputValue("")
    setTargetQuantity("1")
    setFormError("")
  }

  const handleRemoveItem = (id: string) => {
    updateList((draft) => {
      draft.removeItem(id)
    })
  }

  const handleIncrement = (id: string) => {
    mutateItem(id, (item) => {
      if (item.getAcquiredValue() >= item.getTargetValue()) return
      item.incrementAcquired(1)
    })
  }

  const handleDecrement = (id: string) => {
    mutateItem(id, (item) => {
      if (item.getAcquiredValue() === 0) return
      item.decrementAcquired(1)
    })
  }

  const handleToggleChecked = (id: string, checked: boolean) => {
    mutateItem(id, (item) => {
      if (checked) {
        item.check()
      } else {
        item.uncheck()
      }
    })
  }

  const handleTargetChange = (id: string, newTarget: number) => {
    if (Number.isNaN(newTarget) || newTarget < 1) return
    mutateItem(id, (item) => {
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
    })
  }

  if (!listId || !UUID_REGEX.test(listId)) {
    return null
  }

  return (
    <main className="min-h-screen bg-background p-4 md:p-8">
      <div className="mx-auto max-w-2xl">
        <Card>
          <CardHeader>
            <CardTitle className="text-2xl">Shopping List</CardTitle>
            <CardDescription>List ID: {listId}</CardDescription>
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
