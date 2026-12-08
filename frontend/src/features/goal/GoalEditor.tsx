import { useState } from 'react'
import { Button } from '../../shared/Button'
import { ConfirmDialog } from '../../shared/ConfirmDialog'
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
  const [busy, setBusy] = useState<'showing' | 'saving'>()
  const [problem, setProblem] = useState<string>()
  /** Set while the user is asked whether to change the goal: the learned skills it still needs. */
  const [stillLearned, setStillLearned] = useState<string[]>()
  const { summary, roles, stacks, skills, removedIds, needed } = draft
  const nothingPicked = roles.length + stacks.length + skills.length === 0

  /** A list on screen belongs to the picks it was made from, so changing them takes it away. */
  function change(picks: Partial<Draft>) {
    setDraft({ ...draft, ...picks, needed: undefined })
    setProblem(undefined)
  }

  /** Picking something brings back those of its skills that were removed earlier. */
  const stillRemoved = (pickedIds: number[]) => removedIds.filter((id) => !pickedIds.includes(id))

  function remove(skillId: number) {
    setDraft({
      ...draft,
      skills: skills.filter((skill) => skill.id !== skillId),
      removedIds: [...removedIds, skillId],
      needed: needed?.filter((skill) => skill.skillId !== skillId),
    })
    setProblem(undefined)
  }

  async function show() {
    setBusy('showing')
    setProblem(undefined)
    try {
      const preview = await previewGoal({
        roleIds: roles.map((role) => role.id),
        stackIds: stacks.map((stack) => stack.id),
        skillIds: skills.map((skill) => skill.id),
      })
      // A removed skill returns only if one that stays needs it
      const kept = preview.filter(
        (skill) => !removedIds.includes(skill.skillId) || skill.mandatoryFor.some((id) => !removedIds.includes(id)),
      )
      setDraft({ ...draft, needed: kept, removedIds: stillRemoved(kept.map((skill) => skill.skillId)) })
    } catch {
      setProblem('Could not show the skills. Try again.')
    }
    setBusy(undefined)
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
      <p className="mb-6 text-san-marino-800">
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
              className="w-full resize-y rounded-md border border-san-marino-300 bg-white px-3 py-2 focus-visible:outline-2 focus-visible:outline-san-marino-800"
            />
          </label>
          <div>
            <RolePicker
              excludedIds={roles.map((role) => role.id)}
              onPick={(role) => change({ roles: [...roles, role], removedIds: stillRemoved(role.skillIds) })}
            />
            <Picked items={roles} onRemove={(id) => change({ roles: roles.filter((role) => role.id !== id) })} />
          </div>
          <div>
            <StackPicker
              excludedIds={stacks.map((stack) => stack.id)}
              onPick={(stack) => change({ stacks: [...stacks, stack], removedIds: stillRemoved(stack.skillIds) })}
            />
            <Picked items={stacks} onRemove={(id) => change({ stacks: stacks.filter((stack) => stack.id !== id) })} />
          </div>
          <div>
            <SkillPicker
              excludedIds={skills.map((skill) => skill.id)}
              onPick={(skill) => change({ skills: [...skills, skill], removedIds: stillRemoved([skill.id]) })}
            />
            <Picked items={skills} onRemove={(id) => change({ skills: skills.filter((skill) => skill.id !== id) })} />
          </div>
        </div>
        {needed && <SkillList skills={needed} onRemove={remove} />}
        <div className="mt-6 flex flex-col gap-3 sm:flex-row">
          {!needed && !nothingPicked && (
            <Button loading={busy === 'showing'} onClick={show}>
              Show skills
            </Button>
          )}
          {needed && needed.length > 0 && (
            <Button loading={busy === 'saving'} onClick={save}>
              Save
            </Button>
          )}
          {onCancel && (
            <Button variant="secondary" onClick={onCancel}>
              Cancel
            </Button>
          )}
        </div>
      </fieldset>
      {problem && (
        <p role="alert" className="mt-3 text-sm text-danger">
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
