import { useRef } from "react"

const INT_MAX = 0x7fffffff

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

export function useReplicaId() {
  const replicaRef = useRef<number | null>(null)
  if (replicaRef.current === null) {
    replicaRef.current = generateReplicaId()
  }
  return replicaRef.current
}
