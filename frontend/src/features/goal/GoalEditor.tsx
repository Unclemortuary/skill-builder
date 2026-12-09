import { useRef, useState } from 'react'
import { animate } from '../../shared/animate'
import { Button } from '../../shared/Button'
import { ConfirmDialog } from '../../shared/ConfirmDialog'
import { Spinner } from '../../shared/Spinner'
import { useSpinDelay } from '../../shared/useSpinDelay'
import { RolePicker, SkillPicker, StackPicker } from '../catalog'
import { previewGoal, SAVE_FAILED, saveGoal, type Goal, type GoalSkill } from './api'
import { learnedIfSkillsChange, type FetchProfileSkills } from './change'
import type { Draft } from './draft'
import { Picked } from './Picked'
import { SkillList } from './SkillList'

type Props = {
  initial: Draft
  /** POST for a first goal, PUT to replace the saved one. */
  method: 'POST' | 'PUT'
  onSaved: (goal: Goal) => void
  /** Leaves the saved goal as it was. Absent while there is none. */
  onCancel?: () => void
  fetchProfileSkills: FetchProfileSkills
}

/** Picking roles, stacks and skills, trimming the list of skills they need, and saving it. */
export function GoalEditor({ initial, method, onSaved, onCancel, fetchProfileSkills }: Props) {
  const [draft, setDraft] = useState(initial)
  const [busy, setBusy] = useState<'saving'>()
  /** Set while the list for the latest picks is on its way. The list on screen stays until it arrives. */
  const [showing, setShowing] = useState(false)
  const [problem, setProblem] = useState<string>()
  /** Counts the lists asked for, so that only the answer for the latest picks is shown. */
  const requests = useRef(0)
  /** Set while the user is asked whether to change the goal: the learned skills it still needs. */
  const [stillLearned, setStillLearned] = useState<string[]>()
  const { summary, roles, stacks, skills, removedIds, needed } = draft
  const showingDelayed = useSpinDelay(showing)
  const nothingPicked = roles.length + stacks.length + skills.length === 0

  /** The list on screen belongs to the picks it was made from, so changing them asks for a new one. */
  function change(picks: Partial<Draft>) {
    const next = { ...draft, ...picks }
    animate(() => setDraft(next))
    show(next)
  }

  /** Picking something brings back those of its skills that were removed earlier. */
  const stillRemoved = (pickedIds: number[]) => removedIds.filter((id) => !pickedIds.includes(id))

  function remove(skillId: number) {
    animate(() =>
      setDraft({
        ...draft,
        skills: skills.filter((skill) => skill.id !== skillId),
        removedIds: [...removedIds, skillId],
        needed: needed?.filter((skill) => skill.skillId !== skillId),
      }),
    )
    setProblem(undefined)
  }

  async function show({ roles, stacks, skills }: Draft) {
    const request = ++requests.current
    setProblem(undefined)
    if (roles.length + stacks.length + skills.length === 0) {
      setShowing(false)
      setDraft((current) => ({ ...current, needed: undefined }))
      return
    }
    setShowing(true)
    try {
      const preview = await previewGoal({
        roleIds: roles.map((role) => role.id),
        stackIds: stacks.map((stack) => stack.id),
        skillIds: skills.map((skill) => skill.id),
      })
      if (request !== requests.current) return
      // Skills removed meanwhile count as well
      animate(() =>
        setDraft((current) => {
          // A removed skill returns only if one that stays needs it
          const kept = preview.filter(
            (skill) =>
              !current.removedIds.includes(skill.skillId) ||
              skill.mandatoryFor.some((id) => !current.removedIds.includes(id)),
          )
          const keptIds = kept.map((skill) => skill.skillId)
          return { ...current, needed: kept, removedIds: current.removedIds.filter((id) => !keptIds.includes(id)) }
        }),
      )
    } catch {
      if (request !== requests.current) return
      setDraft((current) => ({ ...current, needed: undefined }))
      setProblem('Could not show the skills. Try again.')
    }
    setShowing(false)
  }

  async function store(skills: GoalSkill[]) {
    setBusy('saving')
    const result = await saveGoal(method, { summary, roles, stacks, skills })
    if (typeof result !== 'string') return onSaved(result)
    setProblem(result)
    setBusy(undefined)
  }

  /** Saves straight away, unless it changes the skills of the saved goal. */
  async function save() {
    if (!needed) return
    setBusy('saving')
    setProblem(undefined)
    try {
      // A first goal replaces nothing
      const learned = method === 'PUT' ? await learnedIfSkillsChange(needed, fetchProfileSkills) : undefined
      if (!learned) return await store(needed)
      setStillLearned(learned)
    } catch {
      setProblem(SAVE_FAILED)
    }
    setBusy(undefined)
  }

  return (
    <>
      <h1 className="mb-2 text-2xl font-semibold">Goal</h1>
      <p className="mb-6 text-base-content/70">
        {method === 'POST'
          ? "Great start! Now let's define your career goal."
          : 'This is where you are heading. You can change it whenever your plans change.'}
      </p>
      <fieldset disabled={busy !== undefined}>
        <div className="space-y-4">
          <label className="block max-w-control">
            <span className="mb-1 block text-sm font-medium">Summary</span>
            <textarea
              value={summary}
              onChange={(event) => setDraft({ ...draft, summary: event.target.value })}
              maxLength={2000}
              rows={3}
              placeholder="I want to build Android mobile apps"
              className="textarea w-full resize-y"
            />
          </label>
          <div>
            <RolePicker
              excludedIds={roles.map((role) => role.id)}
              onPick={(role) => change({ roles: [...roles, role], removedIds: stillRemoved(role.skillIds) })}
            />
            <Picked kind="role" items={roles} onRemove={(id) => change({ roles: roles.filter((role) => role.id !== id) })} />
          </div>
          <div>
            <StackPicker
              excludedIds={stacks.map((stack) => stack.id)}
              onPick={(stack) => change({ stacks: [...stacks, stack], removedIds: stillRemoved(stack.skillIds) })}
            />
            <Picked kind="stack" items={stacks} onRemove={(id) => change({ stacks: stacks.filter((stack) => stack.id !== id) })} />
          </div>
          <div>
            <SkillPicker
              excludedIds={skills.map((skill) => skill.id)}
              onPick={(skill) => change({ skills: [...skills, skill], removedIds: stillRemoved([skill.id]) })}
            />
            <Picked kind="skill" items={skills} onRemove={(id) => change({ skills: skills.filter((skill) => skill.id !== id) })} />
          </div>
        </div>
        {needed && (
          <div aria-busy={showing} className={`transition-opacity ${showingDelayed ? 'opacity-50' : ''}`}>
            <SkillList skills={needed} onRemove={remove} />
          </div>
        )}
        <div role="status" className="mt-4 flex h-6 items-center gap-3 text-base-content/70">
          {showingDelayed && (
            <>
              <Spinner />
              Updating your skills
            </>
          )}
        </div>
        <div className="mt-4 flex flex-col gap-3 sm:flex-row">
          {!needed && !nothingPicked && !showing && (
            <Button onClick={() => show(draft)}>Try again</Button>
          )}
          {needed && needed.length > 0 && (
            // Saved only once the list matches the picks
            <fieldset disabled={showing}>
              <Button loading={busy === 'saving'} onClick={save}>
                Save
              </Button>
            </fieldset>
          )}
          {onCancel && (
            <Button variant="secondary" onClick={onCancel}>
              Cancel
            </Button>
          )}
        </div>
      </fieldset>
      {problem && (
        <p role="alert" className="mt-3 text-sm text-error">
          {problem}
        </p>
      )}
      {needed && stillLearned && (
        <ConfirmDialog
          confirmLabel="Save"
          onConfirm={() => {
            setStillLearned(undefined)
            store(needed)
          }}
          onCancel={() => setStillLearned(undefined)}
        >
          <p>Your current learning path will change.</p>
          {stillLearned.length > 0 && (
            <p>
              You already know {stillLearned.map((name) => `'${name}'`).join(', ')}, they stay done in the new path.
            </p>
          )}
        </ConfirmDialog>
      )}
    </>
  )
}
