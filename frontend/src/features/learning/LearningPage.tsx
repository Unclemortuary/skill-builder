import { useCallback, useEffect, useState } from 'react'
import { Button } from '../../shared/Button'
import { Skeleton } from '../../shared/Skeleton'
import { TextLink } from '../../shared/TextLink'
import { useSpinDelay } from '../../shared/useSpinDelay'
import { fetchPath, PathView, type LearningPath, type Step } from '../path'
import { fetchProfileSkills } from '../profile'
import { setLearned } from './api'

type State =
  | { status: 'loading' }
  | { status: 'failed' }
  | { status: 'loaded'; path: LearningPath; profileSkillIds: number[] }

/** The next skill to learn, and the learning path with its steps to tick. Shown once there is a goal. */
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
          setState(
            // No path means no goal, which this page is not shown without
            path
              ? {
                  status: 'loaded',
                  path,
                  profileSkillIds: skills.filter((skill) => skill.source === 'PROFILE').map((skill) => skill.skillId),
                }
              : { status: 'failed' },
          ),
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
        <p role="alert" className="mb-6 text-error">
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
  const nextGroup = path.groups.find((group) => group.steps.some((step) => !step.learned))
  const nextStep = nextGroup?.steps.find((step) => !step.learned)
  return (
    <>
      <h1 className="mb-2 text-2xl font-semibold">Learning</h1>
      {nextGroup && nextStep ? (
        <>
          <p className="mb-6 text-base-content/70">You're on your way! Take it one skill at a time.</p>
          <section className="card card-border mb-10 max-w-xl border-primary/40 bg-base-200 p-6">
            <h2 className="mb-2 text-sm font-medium text-base-content/70">Your next skill to learn:</h2>
            <p className="text-3xl font-bold text-primary">{nextStep.name}</p>
            <p className="mt-3">
              <span className="badge badge-soft">{nextGroup.name}</span>
            </p>
          </section>
        </>
      ) : (
        <p className="mt-6 mb-8 font-medium">
          You did it! You have reached your goal. Ready for a new one? <TextLink to="/goal">Go to Goal</TextLink>
        </p>
      )}
      <section>
        <h2 className="mb-6 text-lg font-semibold">Look at your learning path</h2>
        <PathView
          groups={path.groups}
          nextSkillId={nextStep?.skillId}
          profileSkillIds={profileSkillIds}
          savingId={savingId}
          failedId={failedId}
          onToggle={toggle}
        />
      </section>
    </>
  )
}
