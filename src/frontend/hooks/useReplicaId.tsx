//Responsible for generating and persisting a unique replica ID for the client.
//This is then used by the crdts to identify operations from this client.
//As this is Just 
import { useRef } from "react"

const INT_MAX = 0x7fffffff
const STORAGE_KEY = "shopping-list-replica-id"

function generateReplicaId() {
  const randomInRange = () => Math.floor(Math.random() * (INT_MAX + 1))

  if (typeof window !== "undefined" && window.crypto?.getRandomValues) {
    const buffer = new Uint32Array(1)
    window.crypto.getRandomValues(buffer)
    const candidate = buffer[0] & INT_MAX
    return candidate === 0 ? randomInRange() : candidate
  }
  return randomInRange()
}

function getOrCreateReplicaId() {
  if (typeof window === "undefined") {
    return generateReplicaId()
  }
  try {
    const existing = window.localStorage.getItem(STORAGE_KEY)
    const parsed = existing ? Number.parseInt(existing, 10) : NaN
    if (!Number.isNaN(parsed) && parsed > 0) {
      return parsed
    }
  } catch (error) {
    console.warn("Failed to read replica id from storage", error)
  }
  const next = generateReplicaId()
  try {
    window.localStorage.setItem(STORAGE_KEY, String(next))
  } catch (error) {
    console.warn("Failed to persist replica id", error)
  }
  return next
}

export function useReplicaId() {
  const replicaRef = useRef<number | null>(null)
  if (replicaRef.current === null) {
    replicaRef.current = getOrCreateReplicaId()
  }
  return replicaRef.current
}
