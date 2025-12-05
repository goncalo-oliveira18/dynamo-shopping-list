"use client"

import { useRouter } from "next/navigation"
import { useState } from "react"
import { Button } from "@/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card"
import { ShoppingList } from "@/lib/crdts/ShoppingList.js"

export default function Home() {
  const router = useRouter()
  const [isCreating, setIsCreating] = useState(false)
  const [error, setError] = useState("")

  const handleCreateList = async () => {
    if (isCreating) return
    setError("")
    setIsCreating(true)
    const newId = crypto.randomUUID()
    const list = new ShoppingList(newId, 0)
    try {
      const response = await fetch(`/api/lists/${newId}`, {
        method: "PUT",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(list.toSerializable()),
      })
      if (!response.ok) {
        throw new Error(`Failed to create list (${response.status})`)
      }
      router.push(`/lists/${newId}`)
    } catch (err) {
      setError(err instanceof Error ? err.message : "Unable to create list")
      setIsCreating(false)
    }
  }

  return (
    <main className="min-h-screen bg-background p-4 md:p-8">
      <div className="mx-auto max-w-xl">
        <Card>
          <CardHeader>
            <CardTitle className="text-2xl">Shopping Lists</CardTitle>
            <CardDescription>Create a new collaborative list</CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            <p className="text-muted-foreground">
              Generate a fresh list ID and share the resulting URL with other participants to collaborate in real time.
            </p>
            <Button onClick={handleCreateList} className="w-full" disabled={isCreating}>
              {isCreating ? "Creating..." : "Create new list"}
            </Button>
            {error && <p className="text-sm text-destructive text-center">{error}</p>}
          </CardContent>
        </Card>
      </div>
    </main>
  )
}
