import type { ReactNode } from 'react'
import { Spinner } from './Spinner'
import { useSpinDelay } from './useSpinDelay'

type Props = {
  children: ReactNode
  loading?: boolean
  onClick: () => void
}

export function Button({ children, loading = false, onClick }: Props) {
  const showSpinner = useSpinDelay(loading)

  return (
    <button
      type="button"
      onClick={onClick}
      disabled={loading}
      aria-busy={loading}
      className="relative w-full cursor-pointer rounded-md bg-primary px-4 py-2.5 font-medium text-white hover:bg-san-marino-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-san-marino-800 disabled:cursor-wait disabled:bg-san-marino-200 disabled:text-san-marino-900"
    >
      {/* The label keeps its space under the spinner, so nothing moves */}
      <span className={showSpinner ? 'opacity-0' : undefined}>{children}</span>
      {showSpinner && (
        <span className="absolute inset-0 grid place-items-center">
          <Spinner />
        </span>
      )}
    </button>
  )
}
