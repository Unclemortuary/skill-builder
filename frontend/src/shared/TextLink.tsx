import type { ReactNode } from 'react'
import { Link } from 'react-router'

/** A link to another page of the app, within or below a text. */
export function TextLink({ to, children }: { to: string; children: ReactNode }) {
  return (
    <Link
      to={to}
      className="font-medium text-primary underline focus-visible:outline-2 focus-visible:outline-san-marino-800"
    >
      {children}
    </Link>
  )
}
