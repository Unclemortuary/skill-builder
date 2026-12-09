import type { ReactNode } from 'react'
import { PickedSkills, type Picked } from './PickedSkills'

export type { Picked } from './PickedSkills'

type Props = {
  /** Skills that are in the list to begin with. */
  initial?: Picked[]
  /** Replaces the welcome text. */
  intro?: ReactNode
  /** At least one skill has just been saved. */
  onSaved: () => void
  /** Nothing is left to save. `savedAny` is false if every pick was removed before one was saved. */
  onDone: (savedAny: boolean) => void
}

/** The first skills of an empty profile: pick several, then save them together. */
export function Onboarding({ initial, intro, onSaved, onDone }: Props) {
  return (
    <>
      <h1 className="mb-2 text-2xl font-semibold">Add your skills</h1>
      {intro ?? (
        <p className="mb-6 text-base-content/70">
          I'm glad you are here! Now tell me a bit about yourself. What are you already good at?
        </p>
      )}
      <PickedSkills initial={initial} excludedIds={[]} onSaved={onSaved} onDone={onDone} />
    </>
  )
}
