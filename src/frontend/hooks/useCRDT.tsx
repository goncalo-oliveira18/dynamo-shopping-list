import { useEffect, useState, useCallback } from "react"
import useSWR from "swr"
import { ShoppingList } from "../lib/crdts/ShoppingList"

const BASE_URL = "http://localhost:5001"

export function useShoppingList(listId: string, replicaId: number) {
  const [list, setList] = useState(() => new ShoppingList(listId, replicaId))
  const encodedKey = encodeURIComponent(listId)
  const fetchKey = listId ? `${BASE_URL}/get?key=${encodedKey}` : null

  const { data, mutate } = useSWR(fetchKey, async (url: string) => {
    const res = await fetch(url)
    if (!res.ok) throw new Error(`GET failed for ${url}`)
    return res.json()
  }, {
    refreshInterval: 1200,
    revalidateOnFocus: false,
  })

  // ---- PUT update ----
  const pushUpdate = useCallback(async (newList: ShoppingList) => {
    try {
      await fetch(`${BASE_URL}/put?key=${encodeURIComponent(listId)}`, {
        method: "PUT",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(newList.toSerializable()),
      })
      await mutate()
    } catch (e) {
      console.error("PUT failed", e)
    }
  }, [listId, mutate])

  // ---- Local updates ----
  const updateList = useCallback(
    (fn: (draft: ShoppingList) => void) => {
      setList(prev => {
        const next = ShoppingList.fromSerializable(prev.toSerializable(), replicaId)
        fn(next)
        void pushUpdate(next)
        return next
      })
    },
    [replicaId, pushUpdate]
  )

  // ---- Merge remote state ----
  useEffect(() => {
    if (!data) return
    setList(prev => {
      const localCopy = ShoppingList.fromSerializable(prev.toSerializable(), replicaId)
      const incoming = ShoppingList.fromSerializable(data, replicaId)
      localCopy.merge(incoming)
      return localCopy
    })
  }, [data, replicaId])

  const mergeNow = useCallback(() => mutate(), [mutate])

  return {
    list,
    addItem: (id: string, data: any) =>
      updateList(l => l.addItem(id, data)),
    removeItem: (id: string) =>
      updateList(l => l.removeItem(id)),
    mergeNow,
  }
}
