import { useState } from 'react'
import { Button } from '../../shared/Button'
import { SkillPicker, type Skill } from '../catalog'
import { addSkill, type Entry } from './api'
import { EntryFields } from './EntryFields'
import { NEW_ENTRY } from './levels'

type Picked = { skill: Skill; entry: Entry; problem?: string }

/** The first skills of an empty profile: pick several, then save them together. */
export function Onboarding({ onDone }: { onDone: () => Promise<void> }) {
  const [picked, setPicked] = useState<Picked[]>([])
  const [savedIds, setSavedIds] = useState<number[]>([])
  const [saving, setSaving] = useState(false)

  async function save() {
    setSaving(true)
    const results = await Promise.all(
      picked.map(async (item) => ({ ...item, problem: await addSkill(item.skill.id, item.entry) })),
    )
    const failed = results.filter((item) => item.problem)
    if (failed.length === 0) return onDone()
    // Only the failed ones stay, so saving again retries just those
    setPicked(failed)
    setSavedIds([...savedIds, ...results.filter((item) => !item.problem).map((item) => item.skill.id)])
    setSaving(false)
  }

  function change(skillId: number, entry: Entry) {
    setPicked(picked.map((item) => (item.skill.id === skillId ? { ...item, entry } : item)))
  }

  function remove(skillId: number) {
    const rest = picked.filter((item) => item.skill.id !== skillId)
    setPicked(rest)
    // Nothing left to retry: if some skills were saved, they are the profile now
    if (rest.length === 0) onDone()
  }

  return (
    <>
      <h1 className="mb-6 text-2xl font-semibold">Add your skills</h1>
      <fieldset disabled={saving}>
        <SkillPicker
          excludedIds={[...savedIds, ...picked.map((item) => item.skill.id)]}
          onPick={(skill) => setPicked([...picked, { skill, entry: NEW_ENTRY }])}
        />
        {picked.length > 0 && (
          <>
            <ul className="my-6 space-y-3">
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
