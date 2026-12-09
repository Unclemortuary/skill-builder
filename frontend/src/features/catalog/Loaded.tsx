import { useCallback, useEffect, useState, type ReactNode } from 'react'
import { Button } from '../../shared/Button'
import { useSpinDelay } from '../../shared/useSpinDelay'

type State<T> = { status: 'loading' } | { status: 'failed' } | { status: 'loaded'; items: T[] }

type Props<T> = {
  loadFailure: string
  /** Must stay the same function between renders. */
  fetchItems: () => Promise<T[]>
  children: (items: T[]) => ReactNode
}

/** A catalog list once it has loaded, a placeholder of a picker's size until then. */
export function Loaded<T>({ loadFailure, fetchItems, children }: Props<T>) {
  const [state, setState] = useState<State<T>>({ status: 'loading' })
  const showSkeleton = useSpinDelay(state.status === 'loading')

  const load = useCallback(() => {
    setState({ status: 'loading' })
    fetchItems().then(
      (items) => setState({ status: 'loaded', items }),
      () => setState({ status: 'failed' }),
    )
  }, [fetchItems])

  useEffect(load, [load])

  if (state.status === 'loading') {
    return (
      <div aria-hidden="true" className={`max-w-control ${showSkeleton ? '' : 'invisible'}`}>
        <div className="skeleton h-16" />
      </div>
    )
  }

  if (state.status === 'failed') {
    return (
      <>
        <p role="alert" className="mb-3 text-sm text-error">
          {loadFailure}
        </p>
        <Button variant="secondary" onClick={load}>
          Try again
        </Button>
      </>
    )
  }

  return children(state.items)
}
