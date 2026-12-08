import type { ReactNode } from 'react'

/** The frame of every screen. */
export function Page({ children }: { children: ReactNode }) {
  return (
    <div className="min-h-screen">
      <header className="border-b border-san-marino-200 bg-san-marino-50 px-6 py-4">
        <p className="font-semibold text-san-marino-900">Skill Builder</p>
      </header>
      <main className="mx-auto max-w-sm px-6 py-12">{children}</main>
    </div>
  )
}
