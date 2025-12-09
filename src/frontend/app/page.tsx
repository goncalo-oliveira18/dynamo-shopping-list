"use client"

import { useRouter } from "next/navigation"
import { useCallback, useEffect, useState } from "react"
import { Button } from "@/components/ui/button"
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card"
import { Input } from "@/components/ui/input"
import { ShoppingList } from "@/lib/crdts/ShoppingList.js"
import { listListSnapshots, type StoredListRecord } from "@/lib/storage/shoppingListStore"

export default function Home() {
  const router = useRouter()
  const backendBase = (process.env.NEXT_PUBLIC_CRDT_SERVER ?? "http://localhost:8001").trim()
  const [isCreating, setIsCreating] = useState(false)
  const [error, setError] = useState("")
  const [storedLists, setStoredLists] = useState<StoredListRecord[]>([])
  const [listsError, setListsError] = useState("")
  const [isLoadingLists, setIsLoadingLists] = useState(true)
  const [joinId, setJoinId] = useState("")
  const [joinError, setJoinError] = useState("")
  const [isJoining, setIsJoining] = useState(false)

  const handleCreateList = async () => {
    if (isCreating) return
    setError("")
    setIsCreating(true)
    const newId = crypto.randomUUID()
    const list = new ShoppingList(newId, 0)
    try {
      const response = await fetch(`${backendBase}/put?key=${encodeURIComponent(newId)}`, {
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

  const handleJoinList = async (event?: React.FormEvent<HTMLFormElement>) => {
    event?.preventDefault()
    if (isJoining) return
    const trimmed = joinId.trim()
    if (!trimmed) {
      setJoinError("Enter a list ID to join")
      return
    }
    setJoinError("")
    setIsJoining(true)
    try {
      const res = await fetch(`${backendBase}/get?key=${encodeURIComponent(trimmed)}`, { cache: "no-store" })
      if (!res.ok) {
        throw new Error(res.status === 404 ? "List not found" : "Unable to verify list")
      }
      router.push(`/lists/${trimmed}`)
    } catch (err) {
      setJoinError(err instanceof Error ? err.message : "Unable to join list")
    } finally {
      setIsJoining(false)
    }
  }

  const refreshStoredLists = useCallback(async () => {
    setIsLoadingLists(true)
    setListsError("")
    try {
      const records = await listListSnapshots()
      setStoredLists(records)
    } catch (err) {
      setListsError(err instanceof Error ? err.message : "Failed to read saved lists")
    } finally {
      setIsLoadingLists(false)
    }
  }, [])

  useEffect(() => {
    void refreshStoredLists()
  }, [refreshStoredLists])

  const getItemCount = (snapshot: StoredListRecord["snapshot"]) => {
    const itemsSection = snapshot?.shoppingListItems
    if (!itemsSection || typeof itemsSection !== "object") return 0
    const values = (itemsSection as { values?: Record<string, unknown> }).values
    if (!values || typeof values !== "object") return 0
    return Object.keys(values).length
  }

  const openList = (id: string) => {
    if (!id) return
    router.push(`/lists/${id}`)
  }

  return (
    <main className="min-h-screen bg-background p-4 md:p-8">
      <div className="mx-auto flex max-w-3xl flex-col gap-6">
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
            <div className="space-y-2 border-t pt-4">
              <p className="text-sm font-medium">Join an existing list</p>
              <form onSubmit={handleJoinList} className="space-y-2">
                <div className="flex flex-col gap-2 sm:flex-row">
                  <Input
                    value={joinId}
                    onChange={event => setJoinId(event.target.value)}
                    placeholder="Enter list ID"
                    className="sm:flex-1"
                  />
                  <Button type="submit" className="sm:w-32" disabled={isJoining}>
                    {isJoining ? "Joining..." : "Join"}
                  </Button>
                </div>
                {joinError && <p className="text-sm text-destructive">{joinError}</p>}
              </form>
            </div>
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <div className="flex items-center justify-between gap-3">
              <div>
                <CardTitle className="text-xl">Saved on this device</CardTitle>
                <CardDescription>Lists cached in IndexedDB for quick access</CardDescription>
              </div>
              <Button variant="ghost" size="sm" onClick={refreshStoredLists} disabled={isLoadingLists}>
                {isLoadingLists ? "Refreshing..." : "Refresh"}
              </Button>
            </div>
          </CardHeader>
          <CardContent className="space-y-4">
            {listsError && <p className="text-sm text-destructive">{listsError}</p>}
            {isLoadingLists ? (
              <p className="text-sm text-muted-foreground">Loading saved lists…</p>
            ) : storedLists.length === 0 ? (
              <p className="text-sm text-muted-foreground">No lists stored on this device yet.</p>
            ) : (
              <div className="space-y-3">
                {storedLists.map(record => {
                  const itemCount = getItemCount(record.snapshot)
                  return (
                    <div key={record.id} className="flex items-center justify-between rounded-lg border bg-card/50 px-3 py-2">
                      <div className="min-w-0">
                        <p className="truncate text-sm font-medium">{record.id}</p>
                        <p className="text-xs text-muted-foreground">{itemCount} item{itemCount === 1 ? "" : "s"}</p>
                      </div>
                      <Button variant="outline" size="sm" onClick={() => openList(record.id)}>
                        Open
                      </Button>
                    </div>
                  )
                })}
              </div>
            )}
          </CardContent>
        </Card>
      </div>
    </main>
  )
}
