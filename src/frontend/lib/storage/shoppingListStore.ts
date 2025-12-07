const DB_NAME = "sdle-shopping-lists"
const STORE_NAME = "lists"
const DB_VERSION = 1

export type ShoppingListSnapshot = Record<string, unknown>

const memoryStore = new Map<string, ShoppingListSnapshot>()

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
