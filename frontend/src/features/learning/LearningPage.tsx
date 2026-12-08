import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router'
import { Button } from '../../shared/Button'
import { Skeleton } from '../../shared/Skeleton'
import { useSpinDelay } from '../../shared/useSpinDelay'
import { fetchPath, PathView, type LearningPath } from '../path'

type State = { status: 'loading' } | { status: 'failed' } | { status: 'loaded'; path: LearningPath | null }

/** The learning path, or the way to the Goal page while there is no goal. */
export function LearningPage() {
  const [state, setState] = useState<State>({ status: 'loading' })
  const showSkeleton = useSpinDelay(state.status === 'loading')

  const load = useCallback(() => {
    setState({ status: 'loading' })
    fetchPath().then(
      (path) => setState({ status: 'loaded', path }),
      () => setState({ status: 'failed' }),
    )
  }, [])

  useEffect(load, [load])

  if (state.status === 'loading') return <Skeleton visible={showSkeleton} />

  if (state.status === 'failed') {
    return (
      <>
        <p role="alert" className="mb-6 text-danger">
          Could not load your learning path.
        </p>
        <Button onClick={load}>Try again</Button>
      </>
    )
  }

  const { path } = state
  return (
    <>
      <h1 className="mb-6 text-2xl font-semibold">Learning</h1>
      {path ? (
        <>
          {path.complete && <p className="mb-6 font-medium">You have reached your goal.</p>}
          <PathView groups={path.groups} />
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
