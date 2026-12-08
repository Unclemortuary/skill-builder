import { useState } from 'react'
import { Button } from '../../shared/Button'
import { RolePicker, SkillPicker, StackPicker, type RoleOrStack, type Skill } from '../catalog'
import { previewGoal, type GoalSkill } from './api'
import { Picked } from './Picked'
import { SkillList } from './SkillList'

/** Picking roles, stacks and skills, then seeing every skill they need. */
export function GoalPage() {
  const [roles, setRoles] = useState<RoleOrStack[]>([])
  const [stacks, setStacks] = useState<RoleOrStack[]>([])
  const [skills, setSkills] = useState<Skill[]>([])
  const [needed, setNeeded] = useState<GoalSkill[]>()
  const [loading, setLoading] = useState(false)
  const [failed, setFailed] = useState(false)
  const nothingPicked = roles.length + stacks.length + skills.length === 0

  /** A list on screen belongs to the picks it was made from, so changing them takes it away. */
  function change<T>(set: (picks: T) => void, picks: T) {
    set(picks)
    setNeeded(undefined)
    setFailed(false)
  }

  async function show() {
    setLoading(true)
    setFailed(false)
    try {
      setNeeded(
        await previewGoal({
          roleIds: roles.map((role) => role.id),
          stackIds: stacks.map((stack) => stack.id),
          skillIds: skills.map((skill) => skill.id),
        }),
      )
    } catch {
      setFailed(true)
    }
    setLoading(false)
  }

  return (
    <>
      <h1 className="mb-6 text-2xl font-semibold">Goal</h1>
      <fieldset disabled={loading} className="space-y-4">
        <div>
          <RolePicker
            excludedIds={roles.map((role) => role.id)}
            onPick={(role) => change(setRoles, [...roles, role])}
          />
          <Picked items={roles} onRemove={(id) => change(setRoles, roles.filter((role) => role.id !== id))} />
        </div>
        <div>
          <StackPicker
            excludedIds={stacks.map((stack) => stack.id)}
            onPick={(stack) => change(setStacks, [...stacks, stack])}
          />
          <Picked items={stacks} onRemove={(id) => change(setStacks, stacks.filter((stack) => stack.id !== id))} />
        </div>
        <div>
          <SkillPicker
            excludedIds={skills.map((skill) => skill.id)}
            onPick={(skill) => change(setSkills, [...skills, skill])}
          />
          <Picked items={skills} onRemove={(id) => change(setSkills, skills.filter((skill) => skill.id !== id))} />
        </div>
        {!nothingPicked && (
          <Button loading={loading} onClick={show}>
            Show skills
          </Button>
        )}
      </fieldset>
      {failed && (
        <p role="alert" className="mt-3 text-sm text-danger">
          Could not show the skills. Try again.
        </p>
      )}
      {needed && <SkillList skills={needed} />}
    </>
  )
}
