import { useEffect, useState, useCallback, useRef } from "react"
import { ShoppingList } from "../lib/crdts/ShoppingList.js"
import { loadListSnapshot, saveListSnapshot } from "../lib/storage/shoppingListStore"

const BACKEND_BASE = (process.env.NEXT_PUBLIC_CRDT_SERVER ?? "http://localhost:8001").trim()
const SYNC_INTERVAL_MS = 5000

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
      await fetch(`${BACKEND_BASE}/put?key=${encodeURIComponent(listId)}`, {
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
      const res = await fetch(`${BACKEND_BASE}/get?key=${encodeURIComponent(listId)}`, { cache: "no-store" })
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
