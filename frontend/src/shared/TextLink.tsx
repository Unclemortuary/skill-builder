import type { ReactNode } from 'react'
import { Link } from 'react-router'

/** A link to another page of the app, within or below a text. */
export function TextLink({ to, children }: { to: string; children: ReactNode }) {
  return (
    <Link to={to} className="link link-primary font-medium">
      {children}
    </Link>
  )
}
