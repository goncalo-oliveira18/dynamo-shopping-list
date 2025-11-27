"use client"

import type React from "react"

import { useState } from "react"
import { Button } from "@/components/ui/button"
import { Input } from "@/components/ui/input"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card"
import { Trash2, Plus, Minus } from "lucide-react"
import { Checkbox } from "@/components/ui/checkbox"

interface ShoppingItem {
  id: string
  name: string
  targetQuantity: number
  acquiredQuantity: number
  checked: boolean
  isSimpleCheckbox: boolean // Track if item was created with target of 1
}

export default function ShoppingListPage() {
  const [items, setItems] = useState<ShoppingItem[]>([])
  const [inputValue, setInputValue] = useState("")
  const [targetQuantity, setTargetQuantity] = useState("1")

  const handleAddItem = (e: React.FormEvent) => {
    e.preventDefault()
    if (inputValue.trim()) {
      const target = Number.parseInt(targetQuantity) || 1
      const newItem: ShoppingItem = {
        id: Date.now().toString(),
        name: inputValue.trim(),
        targetQuantity: target,
        acquiredQuantity: 0,
        checked: false,
        isSimpleCheckbox: target === 1,
      }
      setItems([...items, newItem])
      setInputValue("")
      setTargetQuantity("1")
    }
  }

  const handleRemoveItem = (id: string) => {
    setItems(items.filter((item) => item.id !== id))
  }

  const handleIncrement = (id: string) => {
    setItems(
      items.map((item) =>
        item.id === id ? { ...item, acquiredQuantity: Math.min(item.acquiredQuantity + 1, item.targetQuantity) } : item,
      ),
    )
  }

  const handleDecrement = (id: string) => {
    setItems(
      items.map((item) =>
        item.id === id ? { ...item, acquiredQuantity: Math.max(item.acquiredQuantity - 1, 0) } : item,
      ),
    )
  }

  const handleToggleChecked = (id: string) => {
    setItems(items.map((item) => (item.id === id ? { ...item, checked: !item.checked } : item)))
  }

  const handleTargetChange = (id: string, newTarget: number) => {
    if (newTarget >= 1) {
      setItems(
        items.map((item) =>
          item.id === id
            ? { ...item, targetQuantity: newTarget, acquiredQuantity: Math.min(item.acquiredQuantity, newTarget) }
            : item,
        ),
      )
    }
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
                value={targetQuantity}
                onChange={(e) => setTargetQuantity(e.target.value)}
                className="w-24"
              />
              <Button type="submit">Add</Button>
            </form>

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
                          onCheckedChange={() => handleToggleChecked(item.id)}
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
                          onChange={(e) => handleTargetChange(item.id, Number.parseInt(e.target.value) || 1)}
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
