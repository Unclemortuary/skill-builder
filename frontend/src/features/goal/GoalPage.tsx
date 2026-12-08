import { useCallback, useEffect, useState } from 'react'
import { Button } from '../../shared/Button'
import { Skeleton } from '../../shared/Skeleton'
import { useSpinDelay } from '../../shared/useSpinDelay'
import { fetchGoal, type Goal } from './api'
import type { FetchProfileSkills } from './change'
import { EMPTY_DRAFT, type Draft } from './draft'
import { GoalEditor } from './GoalEditor'
import { GoalView } from './GoalView'

type State = { status: 'loading' } | { status: 'failed' } | { status: 'loaded'; goal: Goal | null }

type Props = {
  fetchProfileSkills: FetchProfileSkills
  /** Called instead of showing the goal, once the first one is saved. */
  onFirstGoalSaved: () => void
}

/** The editor while there is no goal, then the saved goal until the user edits it. */
export function GoalPage({ fetchProfileSkills, onFirstGoalSaved }: Props) {
  const [state, setState] = useState<State>({ status: 'loading' })
  /** Set while the saved goal is being edited. */
  const [draft, setDraft] = useState<Draft>()
  const showSkeleton = useSpinDelay(state.status === 'loading')

  const load = useCallback(() => {
    setState({ status: 'loading' })
    fetchGoal().then(
      (goal) => setState({ status: 'loaded', goal }),
      () => setState({ status: 'failed' }),
    )
  }, [])

  useEffect(load, [load])

  if (state.status === 'loading') return <Skeleton visible={showSkeleton} />

  if (state.status === 'failed') {
    return (
      <>
        <p role="alert" className="mb-6 text-danger">
          Could not load your goal.
        </p>
        <Button onClick={load}>Try again</Button>
      </>
    )
  }

  const { goal } = state
  if (goal && !draft) return <GoalView goal={goal} onEdit={setDraft} />

  return (
    <GoalEditor
      initial={draft ?? EMPTY_DRAFT}
      method={goal ? 'PUT' : 'POST'}
      onSaved={(saved) => {
        if (!goal) return onFirstGoalSaved()
        setState({ status: 'loaded', goal: saved })
        setDraft(undefined)
      }}
      onCancel={goal ? () => setDraft(undefined) : undefined}
      fetchProfileSkills={fetchProfileSkills}
    />
  )
}
