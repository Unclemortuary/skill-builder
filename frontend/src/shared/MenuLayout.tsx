import type { ReactNode } from 'react'
import { NavLink } from 'react-router'

type Item = { path: string; name: string; enabled: boolean }

const ITEM = 'rounded-md px-3 py-2 font-medium'

/** A menu to the left of the content, or above it on a narrow screen. A disabled item is no link. */
export function MenuLayout({ items, children }: { items: Item[]; children: ReactNode }) {
  return (
    <div className="flex flex-col gap-8 sm:flex-row lg:gap-12">
      <nav className="flex shrink-0 flex-col gap-1 sm:w-48">
        {items.map((item) =>
          item.enabled ? (
            <NavLink
              key={item.path}
              to={item.path}
              className={({ isActive }) =>
                `${ITEM} focus-visible:outline-2 focus-visible:outline-san-marino-800 ${isActive ? 'bg-san-marino-100 text-san-marino-950' : 'text-san-marino-800 hover:bg-san-marino-50 hover:text-san-marino-950'}`
              }
            >
              {item.name}
            </NavLink>
          ) : (
            <span key={item.path} role="link" aria-disabled="true" className={`${ITEM} cursor-default text-disabled`}>
              {item.name}
            </span>
          ),
        )}
      </nav>
      {/* Capped, so that lines stay readable on very large screens */}
      <div data-wide className="min-w-0 max-w-5xl flex-1">
        {children}
      </div>
    </div>
  )
}
