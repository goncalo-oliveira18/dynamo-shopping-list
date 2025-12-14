// Used to perform operations on shopping lists
import { useEffect, useState, useCallback, useRef } from "react"
import { ShoppingList } from "../lib/crdts/ShoppingList"
import {
  loadCoordinatorHint,
  loadListSnapshot,
  loadSafeNodes,
  saveCoordinatorHint,
  saveListSnapshot,
  saveSafeNodes,
} from "../lib/storage/shoppingListStore"

const DEFAULT_SAFE_NODES = [
  "http://localhost:8000",
  "http://localhost:8001",
  "http://localhost:8002",
]

const coordinatorCache = new Map<string, string>()

const SYNC_INTERVAL_MS = 5000
const SAFE_REFRESH_MS = 5 * 60 * 1000

let safeNodesCache = [...DEFAULT_SAFE_NODES]
let safeNodesLoaded = false
let safeNodesLoadPromise: Promise<void> | null = null

async function ensureSafeNodesLoaded() {
  if (safeNodesLoaded) return

  if (!safeNodesLoadPromise) {
    safeNodesLoadPromise = (async () => {
      try {
        const saved = await loadSafeNodes()
        if (saved.length > 0) {
          safeNodesCache = saved.slice(0, 3)
        }
      } catch (err) {
        console.warn("Failed to load safe nodes", err)
      } finally {
        safeNodesLoaded = true
      }
    })()
  }

  await safeNodesLoadPromise
}

async function refreshSafeNodes(listId: string) {
  await ensureSafeNodesLoaded()

  const candidates: string[] = []
  const cached = coordinatorCache.get(listId)

  if (cached) candidates.push(cached)

  for (const node of safeNodesCache) {
    if (!candidates.includes(node)) candidates.push(node)
  }

  for (const base of candidates) {
    try {
      const res = await fetch(`${base}/nodes/healthy`, { cache: "no-store" })
      if (!res.ok) continue

      const data = await res.json()
      const next = data
        .map((n: any) => (n.host && n.port ? `http://${n.host}:${n.port}` : null))
        .filter(Boolean)

      if (next.length > 0) {
          const unique = new Set<string>(next as string[]);
          safeNodesCache = Array.from(unique).slice(0, 3);

          void saveSafeNodes(safeNodesCache);
          return;
      }

    } catch (_) {
      // ignore, try next
    }
  }
}

async function fetchWithRouting(listId: string, path: string, init?: RequestInit) {
  await ensureSafeNodesLoaded()

  const candidates: string[] = []
  let cached = coordinatorCache.get(listId)

  if (!cached) {
    try {
      const persisted = await loadCoordinatorHint(listId)
      if (persisted) {
        cached = persisted
        coordinatorCache.set(listId, persisted)
      }
    } catch (_) {}
  }

  if (cached) candidates.push(cached)

  for (const node of safeNodesCache) {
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
  const [syncEnabled, setSyncEnabled] = useState(true)
  const [isOffline, setOffline] = useState(false)
  const listRef = useRef(list)

  // keep ref in sync
  useEffect(() => {
    listRef.current = list
  }, [list])

  // recreate list when listId or replicaId changes
  useEffect(() => {
    if (!listId) return
    setList(new ShoppingList(listId, replicaId))
  }, [listId, replicaId])

  const persistSnapshot = useCallback(async (current: ShoppingList) => {
    if (!listId) return
    try {
      await saveListSnapshot(listId, current.toSerializable())
    } catch (err) {
      console.error("Failed to persist snapshot", err)
    }
  }, [listId])

  const pushToServer = useCallback(async (snapshot: ShoppingList) => {
    if (!listId || !syncEnabled) return
    try {
      const serializable = snapshot.toSerializable()
     
      serializable.deleted = Boolean((serializable as any).deleted ?? false)

      await fetchWithRouting(listId,
        `/put?key=${encodeURIComponent(listId)}`,
        {
          method: "PUT",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify(serializable),
        }
      )
    } catch (err) {
      console.warn("PUT failed", err)
    }
  }, [listId, syncEnabled])

  const pullFromServer = useCallback(async () => {
    if (!listId || !syncEnabled) return null
    try {
      const res = await fetchWithRouting(listId,
        `/get?key=${encodeURIComponent(listId)}`,
        { cache: "no-store" }
      )
      if (!res.ok) return null
      return res.json()
    } catch (err) {
      console.warn("GET failed", err)
      return null
    }
  }, [listId, syncEnabled])

  // initial hydration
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
          if (!cancelled) setList(fresh)
          if (syncEnabled) {
            void pushToServer(fresh)
          }
        }
      } catch (err) {
        console.error("Failed to hydrate list", err)
      }
    }

    void hydrate()
    return () => { cancelled = true }
  }, [listId, replicaId, persistSnapshot, pushToServer, syncEnabled])

  // periodic sync
  const syncOnce = useCallback(async () => {
    if (!listId || !syncEnabled) return

    const current = listRef.current
    if (current) {
      await pushToServer(current)
    }

    try {
      const remote = await pullFromServer()
      if (!remote) {
        setOffline(true)
        return
      }

      if (isOffline) setOffline(false)

      setList(prev => {
        const localCopy = ShoppingList.fromSerializable(prev.toSerializable(), replicaId)
        const incoming = ShoppingList.fromSerializable(remote, replicaId)

        localCopy.merge(incoming)
        void persistSnapshot(localCopy)
        return localCopy
      })
    } catch (err) {
      console.error("Failed to pull list", err)
    }
  }, [listId, replicaId, persistSnapshot, pushToServer, pullFromServer, syncEnabled])

  useEffect(() => {
    if (!listId || !syncEnabled) {
      if (!isOffline) setOffline(true)
      return
    }
    let cancelled = false

    void syncOnce()
    void refreshSafeNodes(listId)

    const syncInterval = setInterval(() => {
      if (!cancelled) void syncOnce()
    }, SYNC_INTERVAL_MS)

    const offlineInterval = setInterval(() => setOffline(navigator.onLine!==true), SYNC_INTERVAL_MS); // call the function name only not with function with call `()`

    const safeInterval = setInterval(() => {
      if (!cancelled) void refreshSafeNodes(listId)
    }, SAFE_REFRESH_MS)

    return () => {
      cancelled = true
      clearInterval(syncInterval)
      clearInterval(safeInterval)
      clearInterval(offlineInterval)
    }
  }, [listId, syncOnce, syncEnabled])

  // local-only update
  const updateList = useCallback((fn: (draft: ShoppingList) => void) => {
    setList(prev => {
      if (!listId) return prev
      const next = ShoppingList.fromSerializable(prev.toSerializable(), replicaId)
      fn(next)
      void persistSnapshot(next)
      return next
    })
  }, [listId, replicaId, persistSnapshot])

  return { list, updateList, syncEnabled, setSyncEnabled, isOffline, setOffline }
}
