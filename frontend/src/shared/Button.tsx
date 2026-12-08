import type { ReactNode } from 'react'
import { Spinner } from './Spinner'
import { useSpinDelay } from './useSpinDelay'

const VARIANTS = {
  primary: 'bg-primary text-white hover:bg-san-marino-800 disabled:bg-san-marino-200 disabled:text-san-marino-900',
  secondary:
    'border border-san-marino-300 bg-white text-san-marino-900 hover:bg-san-marino-50 disabled:bg-san-marino-100',
}

type Props = {
  children: ReactNode
  loading?: boolean
  onClick: () => void
  variant?: keyof typeof VARIANTS
}

export function Button({ children, loading = false, onClick, variant = 'primary' }: Props) {
  const showSpinner = useSpinDelay(loading)

  return (
    // As wide as its container, but only as wide as its label in a wide column on a larger screen
    <button
      type="button"
      onClick={onClick}
      disabled={loading}
      aria-busy={loading}
      className={`relative w-full sm:in-data-wide:w-auto cursor-pointer rounded-md px-4 py-2.5 font-medium focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-san-marino-800 disabled:cursor-wait ${VARIANTS[variant]}`}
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
