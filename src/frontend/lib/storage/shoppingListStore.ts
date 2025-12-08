const DB_NAME = "sdle-shopping-lists"
const STORE_NAME = "lists"
const COORD_STORE = "coordinators"
const SAFE_STORE = "safe-nodes"
const DB_VERSION = 3

export type ShoppingListSnapshot = Record<string, unknown>

const memoryStore = new Map<string, ShoppingListSnapshot>()
const memoryCoord = new Map<string, string>()
let memorySafeNodes: string[] = []

const canUseIndexedDB = () => typeof window !== "undefined" && "indexedDB" in window

let dbPromise: Promise<IDBDatabase> | null = null

function getDb(): Promise<IDBDatabase> {
  if (!canUseIndexedDB()) {
    return Promise.reject(new Error("IndexedDB is not available"))
  }
  if (!dbPromise) {
    dbPromise = new Promise((resolve, reject) => {
      const request = window.indexedDB.open(DB_NAME, DB_VERSION)
      request.onerror = () => reject(request.error ?? new Error("Failed to open IndexedDB"))
      request.onupgradeneeded = () => {
        const db = request.result
        if (!db.objectStoreNames.contains(STORE_NAME)) {
          db.createObjectStore(STORE_NAME)
        }
        if (!db.objectStoreNames.contains(COORD_STORE)) {
          db.createObjectStore(COORD_STORE)
        }
        if (!db.objectStoreNames.contains(SAFE_STORE)) {
          db.createObjectStore(SAFE_STORE)
        }
      }
      request.onsuccess = () => resolve(request.result)
    })
  }
  return dbPromise
}

export async function saveListSnapshot(id: string, snapshot: ShoppingListSnapshot): Promise<void> {
  if (!id) return
  if (!canUseIndexedDB()) {
    memoryStore.set(id, snapshot)
    return
  }
  const db = await getDb()
  await new Promise<void>((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, "readwrite")
    const store = tx.objectStore(STORE_NAME)
    const request = store.put(snapshot, id)
    request.onsuccess = () => resolve()
    request.onerror = () => reject(request.error ?? new Error("Failed to save snapshot"))
  })
}

export async function loadListSnapshot(id: string): Promise<ShoppingListSnapshot | null> {
  if (!id) return null
  if (!canUseIndexedDB()) {
    return memoryStore.get(id) ?? null
  }
  const db = await getDb()
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, "readonly")
    const store = tx.objectStore(STORE_NAME)
    const request = store.get(id)
    request.onsuccess = () => {
      resolve((request.result as ShoppingListSnapshot) ?? null)
    }
    request.onerror = () => reject(request.error ?? new Error("Failed to load snapshot"))
  })
}

export async function deleteListSnapshot(id: string): Promise<void> {
  if (!id) return
  if (!canUseIndexedDB()) {
    memoryStore.delete(id)
    memoryCoord.delete(id)
    return
  }
  const db = await getDb()
  await new Promise<void>((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, "readwrite")
    const store = tx.objectStore(STORE_NAME)
    const request = store.delete(id)
    request.onsuccess = () => resolve()
    request.onerror = () => reject(request.error ?? new Error("Failed to delete snapshot"))
  })
  await new Promise<void>((resolve, reject) => {
    const tx = db.transaction(COORD_STORE, "readwrite")
    const store = tx.objectStore(COORD_STORE)
    const request = store.delete(id)
    request.onsuccess = () => resolve()
    request.onerror = () => reject(request.error ?? new Error("Failed to delete coordinator"))
  })
}

export type StoredListRecord = {
  id: string
  snapshot: ShoppingListSnapshot
}

export async function listListSnapshots(): Promise<StoredListRecord[]> {
  if (!canUseIndexedDB()) {
    return Array.from(memoryStore.entries()).map(([id, snapshot]) => ({ id, snapshot }))
  }
  const db = await getDb()
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_NAME, "readonly")
    const store = tx.objectStore(STORE_NAME)
    const records: StoredListRecord[] = []
    const request = store.openCursor()
    request.onsuccess = event => {
      const cursor = (event.target as IDBRequest<IDBCursorWithValue | null>).result
      if (cursor) {
        records.push({ id: String(cursor.key), snapshot: cursor.value as ShoppingListSnapshot })
        cursor.continue()
      } else {
        resolve(records)
      }
    }
    request.onerror = () => reject(request.error ?? new Error("Failed to list snapshots"))
  })
}

// Coordinator hint helpers (persisted per list)
export async function saveCoordinatorHint(id: string, baseUrl: string): Promise<void> {
  if (!id || !baseUrl) return
  if (!canUseIndexedDB()) {
    memoryCoord.set(id, baseUrl)
    return
  }
  const db = await getDb()
  await new Promise<void>((resolve, reject) => {
    const tx = db.transaction(COORD_STORE, "readwrite")
    const store = tx.objectStore(COORD_STORE)
    const request = store.put(baseUrl, id)
    request.onsuccess = () => resolve()
    request.onerror = () => reject(request.error ?? new Error("Failed to save coordinator"))
  })
}

export async function loadCoordinatorHint(id: string): Promise<string | null> {
  if (!id) return null
  if (!canUseIndexedDB()) {
    return memoryCoord.get(id) ?? null
  }
  const db = await getDb()
  return new Promise((resolve, reject) => {
    const tx = db.transaction(COORD_STORE, "readonly")
    const store = tx.objectStore(COORD_STORE)
    const request = store.get(id)
    request.onsuccess = () => {
      const value = request.result as string | undefined
      resolve(value ?? null)
    }
    request.onerror = () => reject(request.error ?? new Error("Failed to load coordinator"))
  })
}

// Safe node list helpers (shared across lists)
export async function saveSafeNodes(nodes: string[]): Promise<void> {
  const trimmed = nodes.filter(Boolean).slice(0, 3)
  if (!canUseIndexedDB()) {
    memorySafeNodes = trimmed
    return
  }
  const db = await getDb()
  await new Promise<void>((resolve, reject) => {
    const tx = db.transaction(SAFE_STORE, "readwrite")
    const store = tx.objectStore(SAFE_STORE)
    const request = store.put(trimmed, "safe")
    request.onsuccess = () => resolve()
    request.onerror = () => reject(request.error ?? new Error("Failed to save safe nodes"))
  })
}

export async function loadSafeNodes(): Promise<string[]> {
  if (!canUseIndexedDB()) {
    return memorySafeNodes.slice(0, 3)
  }
  const db = await getDb()
  return new Promise((resolve, reject) => {
    const tx = db.transaction(SAFE_STORE, "readonly")
    const store = tx.objectStore(SAFE_STORE)
    const request = store.get("safe")
    request.onsuccess = () => {
      const value = (request.result as string[] | undefined) ?? []
      resolve(value.slice(0, 3))
    }
    request.onerror = () => reject(request.error ?? new Error("Failed to load safe nodes"))
  })
}
