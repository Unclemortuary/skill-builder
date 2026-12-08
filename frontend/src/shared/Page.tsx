import type { ReactNode } from 'react'

/** The frame of every screen. `actions` sit at the right end of the header. */
export function Page({ children, actions }: { children: ReactNode; actions?: ReactNode }) {
  return (
    <div className="min-h-screen">
      <header className="flex min-h-18 items-center justify-between gap-4 border-b border-san-marino-200 bg-san-marino-50 px-6 py-3">
        <p className="shrink-0 font-semibold text-san-marino-900">Skill Builder</p>
        {actions}
      </header>
      {/* Wider with a menu, which leaves the content next to it about as wide as without one */}
      <main className="mx-auto max-w-xl px-6 py-12 has-[nav]:max-w-3xl">{children}</main>
    </div>
  )
}
