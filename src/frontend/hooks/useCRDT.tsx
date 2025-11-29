import { useEffect, useState, useCallback } from "react"
import useSWR from "swr"
import { ShoppingList } from "../lib/crdts/ShoppingList.js"

const API_BASE = "/api/lists"

export function useShoppingList(listId: string, replicaId: number) {
  const [list, setList] = useState(() => new ShoppingList(listId, replicaId))
  const fetchKey = listId ? `${API_BASE}/${listId}` : null

  const { data, mutate } = useSWR(fetchKey, async (url: string) => {
    const res = await fetch(url)
    if (!res.ok) throw new Error(`GET failed for ${url}`)
    return res.json()
  }, {
    refreshInterval: 5000,
    revalidateOnFocus: false,
  })

  // ---- PUT update ----
  const pushUpdate = useCallback(async (newList: ShoppingList) => {
    if (!listId) return
    try {
      await fetch(`${API_BASE}/${listId}`, {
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
          if (!listId) return prev
        const next = ShoppingList.fromSerializable(prev.toSerializable(), replicaId)
        fn(next)
        void pushUpdate(next)
        return next
      })
    },
    [listId, replicaId, pushUpdate]
  )

  useEffect(() => {
    if (!listId) return
    setList(new ShoppingList(listId, replicaId))
  }, [listId, replicaId])

  // ---- Merge remote state ----
  useEffect(() => {
    if (!data || !listId) return
    setList(prev => {
      const localCopy = ShoppingList.fromSerializable(prev.toSerializable(), replicaId)
      const incoming = ShoppingList.fromSerializable(data, replicaId)
      localCopy.merge(incoming)
      return localCopy
    })
  }, [data, listId, replicaId])

  const mergeNow = useCallback(() => mutate(), [mutate])

  return {
    list,
    updateList,
    mergeNow,
  }
}
