import type { ReactNode } from 'react'
import { NavLink } from 'react-router'

type Item = { path: string; name: string; enabled: boolean }

/** A menu to the left of the content, or above it on a narrow screen. A disabled item is no link. */
export function MenuLayout({ items, children }: { items: Item[]; children: ReactNode }) {
  return (
    <div className="flex flex-col gap-8 sm:flex-row lg:gap-12">
      <nav className="shrink-0 sm:w-52">
        <ul
          className={`menu menu-horizontal w-full gap-1 rounded-box bg-base-200 p-2 sm:menu-vertical ${items.length === 0 ? 'invisible' : ''}`}
        >
          {items.map((item) => (
            <li key={item.path} className={item.enabled ? undefined : 'menu-disabled'}>
              {item.enabled ? (
                <NavLink
                  to={item.path}
                  className={({ isActive }) => `font-medium ${isActive ? 'menu-active' : ''}`}
                >
                  {item.name}
                </NavLink>
              ) : (
                <span role="link" aria-disabled="true" className="font-medium">
                  {item.name}
                </span>
              )}
            </li>
          ))}
        </ul>
      </nav>
      {/* Capped, so that lines stay readable on very large screens */}
      <div data-wide className="min-w-0 max-w-5xl flex-1">
        {children}
      </div>
    </div>
  )
}
