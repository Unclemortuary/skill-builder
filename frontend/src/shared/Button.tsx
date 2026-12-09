import type { ReactNode } from 'react'
import { Spinner } from './Spinner'
import { useSpinDelay } from './useSpinDelay'

const VARIANTS = {
  primary: 'btn-primary',
  secondary: 'btn-outline border-base-300 hover:border-base-content/40 hover:bg-base-300',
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
      className={`btn relative w-full sm:in-data-wide:w-auto disabled:cursor-wait ${VARIANTS[variant]}`}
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
