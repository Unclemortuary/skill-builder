import { useState, type ReactNode } from 'react'
import { Button } from '../../shared/Button'
import { SkillPicker, type Skill } from '../catalog'
import { addSkill, type Entry } from './api'
import { EntryFields } from './EntryFields'
import { NEW_ENTRY } from './levels'

/** A skill with what the user has entered for it. `problem` is why it could not be saved. */
export type Picked = { skill: Skill; entry: Entry; problem?: string }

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
export function Onboarding({ initial = [], intro, onSaved, onDone }: Props) {
  const [picked, setPicked] = useState<Picked[]>(initial)
  const [savedIds, setSavedIds] = useState<number[]>([])
  const [saving, setSaving] = useState(false)

  async function save() {
    setSaving(true)
    const results = await Promise.all(
      picked.map(async (item) => ({ ...item, problem: await addSkill(item.skill.id, item.entry) })),
    )
    const failed = results.filter((item) => item.problem)
    const added = results.filter((item) => !item.problem).map((item) => item.skill.id)
    if (added.length > 0) onSaved()
    if (failed.length === 0) return onDone(true)
    // Only the failed ones stay, so saving again retries just those
    setPicked(failed)
    setSavedIds([...savedIds, ...added])
    setSaving(false)
  }

  function change(skillId: number, entry: Entry) {
    setPicked(picked.map((item) => (item.skill.id === skillId ? { ...item, entry } : item)))
  }

  function remove(skillId: number) {
    const rest = picked.filter((item) => item.skill.id !== skillId)
    setPicked(rest)
    // Nothing left to retry: if some skills were saved, they are the profile now
    if (rest.length === 0) onDone(savedIds.length > 0)
  }

  return (
    <>
      <h1 className="mb-2 text-2xl font-semibold">Add your skills</h1>
      {intro ?? (
        <p className="mb-6 text-san-marino-800">
          I'm glad you are here! Now tell me a bit about yourself. What are you already good at?
        </p>
      )}
      <fieldset disabled={saving}>
        <SkillPicker
          excludedIds={[...savedIds, ...picked.map((item) => item.skill.id)]}
          onPick={(skill) => setPicked([...picked, { skill, entry: NEW_ENTRY }])}
        />
        {picked.length > 0 && (
          <>
            <ul className="my-6 max-w-control space-y-3">
              {picked.map(({ skill, entry, problem }) => (
                <li key={skill.id} className="rounded-md border border-san-marino-200 p-4">
                  <div className="mb-3 flex items-center justify-between gap-3">
                    <h2 className="font-semibold">{skill.name}</h2>
                    <div className="shrink-0">
                      <Button variant="secondary" onClick={() => remove(skill.id)}>
                        Remove
                      </Button>
                    </div>
                  </div>
                  <EntryFields entry={entry} onChange={(changed) => change(skill.id, changed)} />
                  {problem && (
                    <p role="alert" className="mt-3 text-sm text-danger">
                      {problem}
                    </p>
                  )}
                </li>
              ))}
            </ul>
            <Button loading={saving} onClick={save}>
              Save
            </Button>
          </>
        )}
      </fieldset>
    </>
  )
}
