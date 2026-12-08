import { useCallback, useEffect, useState } from 'react'
import { Button } from '../../shared/Button'
import { Skeleton } from '../../shared/Skeleton'
import { useSpinDelay } from '../../shared/useSpinDelay'
import { fetchProfileSkills, type ProfileSkill } from './api'
import { MySkills } from './MySkills'
import { Onboarding } from './Onboarding'
import type { FetchPath } from './removalWarning'

type State = { status: 'loading' } | { status: 'failed' } | { status: 'loaded'; skills: ProfileSkill[] }

/** Onboarding while the profile is empty, the My skills page once it has a skill. */
export function ProfilePage({ fetchPath }: { fetchPath: FetchPath }) {
  const [state, setState] = useState<State>({ status: 'loading' })
  const showSkeleton = useSpinDelay(state.status === 'loading')

  // Leaves the current content on screen until the answer arrives
  const refresh = useCallback(
    () =>
      fetchProfileSkills().then(
        (skills) => setState({ status: 'loaded', skills }),
        () => setState({ status: 'failed' }),
      ),
    [],
  )

  useEffect(() => {
    refresh()
  }, [refresh])

  if (state.status === 'loading') return <Skeleton visible={showSkeleton} />

  if (state.status === 'failed') {
    return (
      <>
        <p role="alert" className="mb-6 text-danger">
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
    <Onboarding onDone={refresh} />
  ) : (
    <MySkills skills={state.skills} onChanged={refresh} fetchPath={fetchPath} />
  )
}
