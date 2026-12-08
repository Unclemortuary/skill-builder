import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router'
import { Button } from '../../shared/Button'
import { Skeleton } from '../../shared/Skeleton'
import { useSpinDelay } from '../../shared/useSpinDelay'
import { fetchPath, PathView, type LearningPath, type Step } from '../path'
import { fetchProfileSkills } from '../profile'
import { setLearned } from './api'

type State =
  | { status: 'loading' }
  | { status: 'failed' }
  | { status: 'loaded'; path: LearningPath | null; profileSkillIds: number[] }

/** The learning path with its steps to tick, or the way to the Goal page while there is no goal. */
export function LearningPage() {
  const [state, setState] = useState<State>({ status: 'loading' })
  const [savingId, setSavingId] = useState<number>()
  const [failedId, setFailedId] = useState<number>()
  const showSkeleton = useSpinDelay(state.status === 'loading')

  // Leaves the current content on screen until the answer arrives
  const refresh = useCallback(
    () =>
      Promise.all([fetchPath(), fetchProfileSkills()]).then(
        ([path, skills]) =>
          setState({
            status: 'loaded',
            path,
            profileSkillIds: skills.filter((skill) => skill.source === 'PROFILE').map((skill) => skill.skillId),
          }),
        () => setState({ status: 'failed' }),
      ),
    [],
  )

  useEffect(() => {
    refresh()
  }, [refresh])

  async function toggle(step: Step) {
    // One change at a time: each answer replaces the whole path
    if (savingId !== undefined) return
    setSavingId(step.skillId)
    setFailedId(undefined)
    const result = await setLearned(step.skillId, !step.learned)
    if (result === 'outdated') {
      await refresh()
    } else if (result) {
      setState((current) => (current.status === 'loaded' ? { ...current, path: result } : current))
    } else {
      setFailedId(step.skillId)
    }
    setSavingId(undefined)
  }

  if (state.status === 'loading') return <Skeleton visible={showSkeleton} />

  if (state.status === 'failed') {
    return (
      <>
        <p role="alert" className="mb-6 text-danger">
          Could not load your learning path.
        </p>
        <Button
          onClick={() => {
            setState({ status: 'loading' })
            refresh()
          }}
        >
          Try again
        </Button>
      </>
    )
  }

  const { path, profileSkillIds } = state
  const nextStep = path?.groups.flatMap((group) => group.steps).find((step) => !step.learned)
  return (
    <>
      <h1 className="mb-6 text-2xl font-semibold">Learning</h1>
      {path ? (
        <>
          {path.complete && <p className="mb-6 font-medium">You have reached your goal.</p>}
          <PathView
            groups={path.groups}
            nextSkillId={nextStep?.skillId}
            profileSkillIds={profileSkillIds}
            savingId={savingId}
            failedId={failedId}
            onToggle={toggle}
          />
        </>
      ) : (
        <>
          <p className="mb-3">Set a goal first.</p>
          <Link
            to="/goal"
            className="font-medium text-primary underline focus-visible:outline-2 focus-visible:outline-san-marino-800"
          >
            Go to Goal
          </Link>
        </>
      )}
    </>
  )
}
