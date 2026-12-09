import type { ReactNode } from 'react'

/** The frame of every screen. `actions` sit at the right end of the header. */
export function Page({ children, actions }: { children: ReactNode; actions?: ReactNode }) {
  return (
    <div className="min-h-screen">
      <header className="navbar min-h-18 gap-4 border-b border-base-300 bg-base-200 px-6">
        <p className="navbar-start shrink-0 text-lg font-bold tracking-tight">
          <span aria-hidden="true" className="mr-2 inline-block size-3 rounded-full bg-primary" />
          Skill Builder
        </p>
        <div className="navbar-end min-w-0">{actions}</div>
      </header>
      {/* A narrow centred column, except with a menu, which starts at the left edge of the window */}
      <main className="mx-auto max-w-xl px-6 py-12 has-[nav]:max-w-none">{children}</main>
    </div>
  )
}
