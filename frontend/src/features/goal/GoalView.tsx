import { useState } from 'react'
import { Button } from '../../shared/Button'
import type { Goal } from './api'
import { toDraft, type Draft } from './draft'
import { SkillList } from './SkillList'

/** The saved goal, and the way to change it. */
export function GoalView({ goal, onEdit }: { goal: Goal; onEdit: (draft: Draft) => void }) {
  const [opening, setOpening] = useState(false)
  const [failed, setFailed] = useState(false)

  async function edit() {
    setOpening(true)
    setFailed(false)
    try {
      onEdit(await toDraft(goal))
    } catch {
      setFailed(true)
      setOpening(false)
    }
  }

  return (
    <>
      <h1 className="mb-2 text-2xl font-semibold">Goal</h1>
      <p className="mb-6 text-san-marino-800">
        This is where you are heading. You can change it whenever your plans change.
      </p>
      {goal.summary && <p className="mb-4 break-words whitespace-pre-line">{goal.summary}</p>}
      {goal.roles.length > 0 && <p>Roles: {goal.roles.map((role) => role.name).join(', ')}</p>}
      {goal.stacks.length > 0 && <p>Stacks: {goal.stacks.map((stack) => stack.name).join(', ')}</p>}
      <SkillList skills={goal.skills} />
      <div className="mt-6">
        <Button loading={opening} onClick={edit}>
          Edit
        </Button>
      </div>
      {failed && (
        <p role="alert" className="mt-3 text-sm text-danger">
          Could not edit your goal. Try again.
        </p>
      )}
    </>
  )
}
