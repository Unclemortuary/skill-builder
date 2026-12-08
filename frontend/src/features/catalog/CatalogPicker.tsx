import { useCallback, useEffect, useState } from 'react'
import { Button } from '../../shared/Button'
import { useSpinDelay } from '../../shared/useSpinDelay'

type Item = { id: number | string; name: string }

type State<T> = { status: 'loading' } | { status: 'failed' } | { status: 'loaded'; items: T[] }

type Props<T extends Item> = {
  label: string
  placeholder: string
  loadFailure: string
  /** Must stay the same function between renders. */
  fetchItems: () => Promise<T[]>
  /** Items that are not offered. */
  excludedIds: T['id'][]
  onPick: (item: T) => void
}

/** Choosing one item of a catalog list. */
export function CatalogPicker<T extends Item>(props: Props<T>) {
  const { label, placeholder, loadFailure, fetchItems, excludedIds, onPick } = props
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
      <div aria-hidden="true" className={`max-w-control ${showSkeleton ? 'animate-pulse' : 'invisible'}`}>
        <div className="h-17 rounded-md bg-san-marino-100" />
      </div>
    )
  }

  if (state.status === 'failed') {
    return (
      <>
        <p role="alert" className="mb-3 text-sm text-danger">
          {loadFailure}
        </p>
        <Button variant="secondary" onClick={load}>
          Try again
        </Button>
      </>
    )
  }

  return (
    <label className="block max-w-control">
      <span className="mb-1 block text-sm font-medium">{label}</span>
      <select
        value=""
        onChange={(event) => {
          const picked = state.items.find((item) => String(item.id) === event.target.value)
          if (picked) onPick(picked)
        }}
        className="h-11 w-full rounded-md border border-san-marino-300 bg-white px-3 focus-visible:outline-2 focus-visible:outline-san-marino-800"
      >
        <option value="" disabled>
          {placeholder}
        </option>
        {state.items
          .filter((item) => !excludedIds.includes(item.id))
          .map((item) => (
            <option key={item.id} value={item.id}>
              {item.name}
            </option>
          ))}
      </select>
    </label>
  )
}
