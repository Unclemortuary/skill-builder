import { useEffect, useState } from 'react'

const DELAY_MS = 200

/** True once `loading` has lasted long enough to be worth showing, so fast responses do not flash. */
export function useSpinDelay(loading: boolean) {
  const [elapsed, setElapsed] = useState(false)

  useEffect(() => {
    if (!loading) return
    const timer = setTimeout(() => setElapsed(true), DELAY_MS)
    return () => {
      clearTimeout(timer)
      setElapsed(false)
    }
  }, [loading])

  return loading && elapsed
}
