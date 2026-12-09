import { useState } from 'react'
import { Button } from '../../shared/Button'
import { ConfirmDialog } from '../../shared/ConfirmDialog'
import { removeSkill, updateSkill, type Entry, type ProfileSkill } from './api'
import { EntryFields } from './EntryFields'
import { LEVEL_NAMES } from './levels'
import { PickedSkills } from './PickedSkills'
import { removalWarning, type FetchPath } from './removalWarning'

type Props = {
  skills: ProfileSkill[]
  /** Reloads the skills after one was added, changed or removed. */
  onChanged: () => Promise<void>
  fetchPath: FetchPath
}

export function MySkills({ skills, onChanged, fetchPath }: Props) {
  return (
    <>
      <h1 className="mb-2 text-2xl font-semibold">My skills</h1>
      <p className="mb-6 text-base-content/70">Here is what you bring with you. Keep it up to date as you grow.</p>
      <ul className="mb-8 max-w-control space-y-3">
        {skills.map((skill) => (
          <SkillItem key={skill.skillId} skill={skill} onChanged={onChanged} fetchPath={fetchPath} />
        ))}
      </ul>
      <h2 className="mb-3 text-lg font-semibold">Add skills</h2>
      <PickedSkills excludedIds={skills.map((skill) => skill.skillId)} onSaved={onChanged} onDone={() => {}} />
    </>
  )
}

/** One skill of the profile, either shown or being edited. */
function SkillItem({ skill, onChanged, fetchPath }: Omit<Props, 'skills'> & { skill: ProfileSkill }) {
  const [entry, setEntry] = useState<Entry>()
  const [busy, setBusy] = useState<'saving' | 'removing'>()
  const [problem, setProblem] = useState<string>()
  /** Set while the user is asked whether to remove the skill. */
  const [warning, setWarning] = useState<string>()

  async function run(action: 'saving' | 'removing', request: () => Promise<string | undefined>) {
    setBusy(action)
    setProblem(undefined)
    const failure = await request()
    if (!failure) {
      await onChanged()
      setEntry(undefined)
    }
    setProblem(failure)
    setBusy(undefined)
  }

  const remove = () => run('removing', () => removeSkill(skill.skillId))

  /** Removes straight away, unless there is something to warn about first. */
  async function askToRemove() {
    setBusy('removing')
    setProblem(undefined)
    const message = await removalWarning(skill, fetchPath)
    if (!message) return remove()
    setWarning(message)
    setBusy(undefined)
  }

  function stopEditing() {
    setEntry(undefined)
    setProblem(undefined)
  }

  return (
    <li style={{ viewTransitionName: `profile-${skill.skillId}` }} className="card card-border border-base-300 bg-base-200 p-5">
      <fieldset disabled={busy !== undefined}>
        <div className="flex items-center justify-between gap-3">
          <div>
            <h2 className="font-semibold">{skill.name}</h2>
            {!entry && (
              <p className="text-sm text-base-content/70">
                {LEVEL_NAMES[skill.level]}, {skill.years} {skill.years === 1 ? 'year' : 'years'}
              </p>
            )}
          </div>
          {!entry && (
            <div className="flex shrink-0 gap-2">
              <div>
                <Button
                  variant="secondary"
                  onClick={() => {
                    setEntry({ level: skill.level, years: String(skill.years) })
                    setProblem(undefined)
                  }}
                >
                  Edit
                </Button>
              </div>
              <div>
                <Button variant="secondary" loading={busy === 'removing'} onClick={askToRemove}>
                  Remove
                </Button>
              </div>
            </div>
          )}
        </div>
        {entry && (
          <div className="mt-3">
            <EntryFields entry={entry} onChange={setEntry} />
            <div className="mt-3 flex justify-end gap-2">
              <div>
                <Button variant="secondary" onClick={stopEditing}>
                  Cancel
                </Button>
              </div>
              <div>
                <Button loading={busy === 'saving'} onClick={() => run('saving', () => updateSkill(skill.skillId, entry))}>
                  Save
                </Button>
              </div>
            </div>
          </div>
        )}
        {problem && (
          <p role="alert" className="mt-3 text-sm text-error">
            {problem}
          </p>
        )}
      </fieldset>
      {warning && (
        <ConfirmDialog
          confirmLabel="Remove"
          onConfirm={() => {
            setWarning(undefined)
            remove()
          }}
          onCancel={() => setWarning(undefined)}
        >
          <p>{warning}</p>
        </ConfirmDialog>
      )}
    </li>
  )
}
