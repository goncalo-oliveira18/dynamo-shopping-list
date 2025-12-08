import { useEffect, useState, useCallback, useRef } from "react"
import { ShoppingList } from "../lib/crdts/ShoppingList.js"
import { loadCoordinatorHint, loadListSnapshot, saveCoordinatorHint, saveListSnapshot } from "../lib/storage/shoppingListStore"

const SAFE_NODES = [
  "http://localhost:8001",
  "http://localhost:8002",
  "http://localhost:8003",
]

// Per-list coordinator cache (in-memory). Updated from response headers.
const coordinatorCache = new Map<string, string>()
const SYNC_INTERVAL_MS = 5000

async function fetchWithRouting(listId: string, path: string, init?: RequestInit) {
  const candidates = [] as string[]
  let cached = coordinatorCache.get(listId)

  if (!cached) {
    try {
      const persisted = await loadCoordinatorHint(listId)
      if (persisted) {
        cached = persisted
        coordinatorCache.set(listId, persisted)
      }
    } catch (err) {
      console.warn("Failed to load coordinator hint", err)
    }
  }

  if (cached) candidates.push(cached)
  for (const node of SAFE_NODES) {
    if (!candidates.includes(node)) candidates.push(node)
  }

  let lastError: unknown = null
  for (const base of candidates) {
    try {
      const res = await fetch(`${base}${path}`, init)
      const addr = res.headers.get("X-Coordinator-Address")?.trim()
      const port = res.headers.get("X-Coordinator-Port")?.trim()
      if (addr && port) {
        const nextCoord = `http://${addr}:${port}`
        coordinatorCache.set(listId, nextCoord)
        void saveCoordinatorHint(listId, nextCoord)
      }
      if (!res.ok) {
        lastError = new Error(`HTTP ${res.status}`)
        continue
      }
      return res
    } catch (err) {
      lastError = err
    }
  }
  throw lastError ?? new Error("All nodes failed")
}

export function useShoppingList(listId: string, replicaId: number) {
  const [list, setList] = useState(() => new ShoppingList(listId, replicaId))
  const listRef = useRef(list)

  useEffect(() => {
    listRef.current = list
  }, [list])

  useEffect(() => {
    if (!listId) return
    setList(new ShoppingList(listId, replicaId))
  }, [listId, replicaId])

  const persistSnapshot = useCallback(async (currentList: ShoppingList) => {
    if (!listId) return
    try {
      await saveListSnapshot(listId, currentList.toSerializable())
    } catch (error) {
      console.error("Failed to persist snapshot", error)
    }
  }, [listId])

  const pushToServer = useCallback(async (snapshot: ShoppingList) => {
    console.log("snapshot sent to server:", snapshot.toSerializable())
    if (!listId) return
    try {
      await fetchWithRouting(listId, `/put?key=${encodeURIComponent(listId)}`, {
        method: "PUT",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(snapshot.toSerializable()),
      })
    } catch (error) {
      console.warn("PUT failed", error)
    }
  }, [listId])

  useEffect(() => {
    if (!listId) return
    let cancelled = false
    const hydrate = async () => {
      try {
        const snapshot = await loadListSnapshot(listId)
        if (cancelled) return
        if (snapshot) {
          setList(ShoppingList.fromSerializable(snapshot, replicaId))
        } else {
          const fresh = new ShoppingList(listId, replicaId)
          await persistSnapshot(fresh)
          if (!cancelled) {
            setList(fresh)
          }
          void pushToServer(fresh)
        }
      } catch (error) {
        console.error("Failed to hydrate list", error)
      }
    }
    void hydrate()
    return () => {
      cancelled = true
    }
  }, [listId, replicaId, persistSnapshot, pushToServer])

  const pullFromServer = useCallback(async () => {
    if (!listId) return null
    try {
      const res = await fetchWithRouting(listId, `/get?key=${encodeURIComponent(listId)}`, { cache: "no-store" })
      if (!res.ok) return null
      return res.json()
    } catch (error) {
      console.warn("GET failed, keeping local state", error)
      return null
    }
  }, [listId])

  const syncOnce = useCallback(async () => {
    if (!listId) return
    const current = listRef.current
    if (current) {
      console.log("pushing to server:", current)
      await pushToServer(current)
    }
    try {
      const remote = await pullFromServer()
      if (remote) {
        setList(prev => {
          const localCopy = ShoppingList.fromSerializable(prev.toSerializable(), replicaId)
          const incoming = ShoppingList.fromSerializable(remote, replicaId)
          console.log("Pulled remote changes:", incoming)
          console.log("i got these from", incoming.replicaId)
          
          localCopy.merge(incoming)
          console.log("Merged remote changes into local copy")
          console.log("Local copy after merge:", localCopy)
          void persistSnapshot(localCopy)
          return localCopy
        })
      }
    } catch (error) {
      console.error("Failed to pull list", error)
    }
  }, [listId, replicaId, persistSnapshot, pullFromServer, pushToServer])

  useEffect(() => {
    if (!listId) return
    let cancelled = false
    void syncOnce()
    const interval = window.setInterval(() => {
      if (!cancelled) void syncOnce()
    }, SYNC_INTERVAL_MS)
    return () => {
      cancelled = true
      window.clearInterval(interval)
    }
  }, [listId, syncOnce])

  const updateList = useCallback((fn: (draft: ShoppingList) => void) => {
    setList(prev => {
      if (!listId) return prev
      const next = ShoppingList.fromSerializable(prev.toSerializable(), replicaId)
      fn(next)
      void persistSnapshot(next)
      return next
    })
  }, [listId, replicaId, persistSnapshot])

  const mergeNow = useCallback(() => syncOnce(), [syncOnce])

  return {
    list,
    updateList,
    mergeNow,
  }
}
