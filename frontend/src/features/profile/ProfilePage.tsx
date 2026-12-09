import { useCallback, useEffect, useState } from 'react'
import { animate } from '../../shared/animate'
import { Button } from '../../shared/Button'
import { Skeleton } from '../../shared/Skeleton'
import { useSpinDelay } from '../../shared/useSpinDelay'
import { fetchProfileSkills, type ProfileSkill } from './api'
import { MySkills } from './MySkills'
import { OnboardingFlow } from './OnboardingFlow'
import type { FetchPath } from './removalWarning'

type State = { status: 'loading' } | { status: 'failed' } | { status: 'loaded'; skills: ProfileSkill[] }

type Props = {
  fetchPath: FetchPath
  /** Told whether the profile has a skill, each time that is known anew. Must stay the same function. */
  onHasSkills: (hasSkills: boolean) => void
  /** Called instead of showing the first skills, once all are saved. Absent to stay on this page. */
  onFirstSkillsSaved?: () => void
}

/** Onboarding while the profile is empty, the My skills page once it has a skill. */
export function ProfilePage({ fetchPath, onHasSkills, onFirstSkillsSaved }: Props) {
  const [state, setState] = useState<State>({ status: 'loading' })
  const showSkeleton = useSpinDelay(state.status === 'loading')

  // Leaves the current content on screen until the answer arrives
  const refresh = useCallback(
    () =>
      fetchProfileSkills().then(
        (skills) => {
          animate(() => setState({ status: 'loaded', skills }))
          onHasSkills(skills.length > 0)
        },
        () => setState({ status: 'failed' }),
      ),
    [onHasSkills],
  )

  useEffect(() => {
    refresh()
  }, [refresh])

  if (state.status === 'loading') return <Skeleton visible={showSkeleton} />

  if (state.status === 'failed') {
    return (
      <>
        <p role="alert" className="mb-6 text-error">
          Could not load your skills.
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

  return state.skills.length === 0 ? (
    <OnboardingFlow
      onSaved={() => onHasSkills(true)}
      onDone={(savedAny) => (savedAny && onFirstSkillsSaved ? onFirstSkillsSaved() : refresh())}
    />
  ) : (
    <MySkills skills={state.skills} onChanged={refresh} fetchPath={fetchPath} />
  )
}
