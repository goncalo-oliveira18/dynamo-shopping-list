"use client"

import React, { useCallback, useEffect, useMemo, useState } from "react"
import { useParams, useRouter } from "next/navigation"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card"
import { Trash2, Plus, Minus } from "lucide-react"
import { Checkbox } from "@/components/ui/checkbox"
import { ShoppingListItem } from "@/lib/crdts/ShoppingListItem"
import { useShoppingList } from "@/hooks/useShoppingList"
import { useReplicaId } from "@/hooks/useReplicaId"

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

  const { list, updateList, syncEnabled, setSyncEnabled, isOffline, setOffline } = useShoppingList(listId ?? "", replicaId)

  const isDeleted = Boolean(list?.getDeleted())

  const itemsMap = useMemo(() => {
    if (!list) {
      return new Map<string, ShoppingListItem>()
    }
    return list.getShoppingListItems().getAll()
  }, [list])

  const items = useMemo(
    () =>
      Array.from(itemsMap.entries()).sort(([aId], [bId]) =>
        aId.localeCompare(bId, undefined, { sensitivity: "base", numeric: true })
      ),
    [itemsMap],
  )

  const mutateItem = useCallback(
    (id: string, mutator: (item: ShoppingListItem) => void) => {
      updateList((draft) => {
        const item = draft.getShoppingListItems().get(id)
        if (!item) return
        mutator(item)
      })
    },
    [updateList],
  )

  const applyTargetUpdate = useCallback((item: ShoppingListItem, desiredTarget: number) => {
    const normalizedTarget = Math.max(1, Math.floor(desiredTarget))
    const currentTarget = item.getTargetValue()
    if (normalizedTarget === currentTarget) return
    if (normalizedTarget > currentTarget) {
      item.incrementTarget(normalizedTarget - currentTarget)
    } else {
      item.decrementTarget(currentTarget - normalizedTarget)
      const currentAcquired = item.getAcquiredValue()
      if (currentAcquired > normalizedTarget) {
        item.decrementAcquired(currentAcquired - normalizedTarget)
      }
    }
  }, [])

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

  const adjustTargetQuantity = useCallback(
    (id: string, delta: number) => {
      mutateItem(id, (item) => {
        const currentTarget = item.getTargetValue()
        const nextTarget = Math.max(1, currentTarget + delta)
        applyTargetUpdate(item, nextTarget)
      })
    },
    [applyTargetUpdate, mutateItem],
  )

  const handleTargetIncrement = useCallback((id: string) => {
    adjustTargetQuantity(id, 1)
  }, [adjustTargetQuantity])

  const handleTargetDecrement = useCallback((id: string) => {
    adjustTargetQuantity(id, -1)
  }, [adjustTargetQuantity])

  const handleToggleChecked = (id: string, checked: boolean) => {
    mutateItem(id, (item) => {
      if (checked) {
        item.check()
      } else {
        item.uncheck()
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
          <CardHeader className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
            <div className="space-y-1">
              <CardTitle className="text-2xl">Shopping List</CardTitle>
              <CardDescription>List ID: {listId}</CardDescription>
              <div className="flex items-center gap-2 text-sm">
                <span
                  className={`rounded-full border px-3 py-1 text-xs font-semibold transition-colors ${
                    syncEnabled
                      ? "border-emerald-300 bg-emerald-100 text-emerald-700"
                      : "border-amber-300 bg-amber-100 text-amber-700"
                  }`}
                >
                  {syncEnabled ? "Sync On" : "Sync Off"}
                </span>
                <span
                  className={`rounded-full border px-3 py-1 text-xs font-semibold transition-colors ${
                    isOffline
                      ? "border-amber-300 bg-amber-100 text-amber-700"
                      : "border-emerald-300 bg-emerald-100 text-emerald-700"
                  }`}
                >
                  {isOffline ? "Offline" : "Online"}
                </span>
              </div>
            </div>
            <div className="flex items-center gap-2">
              <Button
                variant={syncEnabled ? "outline" : "default"}
                size="sm"
                onClick={() => setSyncEnabled((prev) => !prev)}
                aria-pressed={syncEnabled}
                className="transition-all"
              >
                {syncEnabled ? "Turn Sync Off" : "Turn Sync On"}
              </Button>

              {!isDeleted && (
                <Button
                  variant="destructive"
                  size="sm"
                  className="bg-destructive text-white hover:bg-destructive/90"
                  onClick={() => {
                    // mark the list as deleted in the CRDT; sync/push will happen by the useShoppingList sync loop
                    updateList((draft) => {
                      // `deleted` is now a plain boolean on the CRDT instance
                      if (typeof (draft as any).setDeleted === "function") {
                        (draft as any).setDeleted(true)
                      } else {
                        ;(draft as any).deleted = true
                      }
                    })
                  }}
                >
                  Delete
                </Button>
              )}
            </div>
          </CardHeader>
          <CardContent className="space-y-4">
            {isDeleted ? (
              <p className="text-sm text-destructive">This list was permanently deleted</p>
            ) : (
              <>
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
                    {items.map(([id, item]) => {
                      const isCheckbox = item.getItemTypeValue() === ShoppingListItem.ItemType.CHECKBOX
                      const acquired = item.getAcquiredValue()
                      const target = item.getTargetValue()
                      const checked = item.isCheckedValue()
                      const isQuantityComplete = !isCheckbox && target > 0 && acquired >= target
                      return (
                        <li key={id} className="rounded-lg border bg-card p-4">
                          <div className="flex flex-col gap-3 md:flex-row md:items-center md:justify-between">
                            <div className="flex items-center gap-3 min-w-0">
                              {isCheckbox ? (
                                <Checkbox
                                  checked={checked}
                                  onCheckedChange={(next) => handleToggleChecked(id, next === true)}
                                  aria-label={`Mark ${id} as complete`}
                                />
                              ) : (
                                <div className="w-5" />
                              )}
                              <span
                                className={`flex-1 truncate text-base font-medium ${
                                  checked || isQuantityComplete
                                    ? "text-muted-foreground line-through"
                                    : "text-foreground"
                                }`}
                              >
                                {id}
                              </span>
                            </div>
                            <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:gap-4">
                              {isCheckbox ? (
                                <span
                                  className={`text-sm font-medium ${
                                    checked ? "text-emerald-500" : "text-amber-500"
                                  }`}
                                >
                                  {checked ? "Completed" : "Pending"}
                                </span>
                              ) : (
                                <>
                                  <div className="flex items-center gap-2">
                                    <Button
                                      variant="outline"
                                      size="icon"
                                      onClick={() => handleDecrement(id)}
                                      disabled={acquired === 0}
                                      className="h-8 w-8"
                                      aria-label={`Decrease acquired for ${id}`}
                                    >
                                      <Minus className="h-3 w-3" />
                                    </Button>
                                    <div className="min-w-16 text-center text-sm font-semibold">
                                      {acquired}/{target}
                                    </div>
                                    <Button
                                      variant="outline"
                                      size="icon"
                                      onClick={() => handleIncrement(id)}
                                      disabled={acquired === target}
                                      className="h-8 w-8"
                                      aria-label={`Increase acquired for ${id}`}
                                    >
                                      <Plus className="h-3 w-3" />
                                    </Button>
                                  </div>
                                  <div className="flex items-center gap-2">
                                    <Button
                                      variant="outline"
                                      size="icon"
                                      onClick={() => handleTargetDecrement(id)}
                                      disabled={target <= 1}
                                      className="h-8 w-8"
                                      aria-label={`Decrease target for ${id}`}
                                    >
                                      <Minus className="h-3 w-3" />
                                    </Button>
                                    <div className="min-w-16 text-center text-xs font-semibold uppercase tracking-wide text-muted-foreground">
                                      Target {target}
                                    </div>
                                    <Button
                                      variant="outline"
                                      size="icon"
                                      onClick={() => handleTargetIncrement(id)}
                                      className="h-8 w-8"
                                      aria-label={`Increase target for ${id}`}
                                    >
                                      <Plus className="h-3 w-3" />
                                    </Button>
                                  </div>
                                  <span
                                    className={`text-sm font-medium ${
                                      isQuantityComplete ? "text-emerald-500" : "text-amber-500"
                                    }`}
                                  >
                                    {isQuantityComplete
                                      ? "Completed"
                                      : `${Math.max(0, target - acquired)} remaining`}
                                  </span>
                                </>
                              )}
                              <Button
                                variant="ghost"
                                size="icon"
                                onClick={() => handleRemoveItem(id)}
                                aria-label={`Remove ${id}`}
                              >
                                <Trash2 className="h-4 w-4 text-muted-foreground hover:text-destructive" />
                              </Button>
                            </div>
                          </div>
                        </li>
                      )
                    })}
                  </ul>
                )}

                {items.length > 0 && (
                  <p className="text-sm text-muted-foreground text-center pt-2">Total items: {items.length}</p>
                )}
              </>
            )}
          </CardContent>
        </Card>
      </div>
    </main>
  )
}
