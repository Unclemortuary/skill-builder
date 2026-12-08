import { useCallback, useEffect, useState } from 'react'
import { Button } from '../../shared/Button'
import { Page } from '../../shared/Page'
import { useSpinDelay } from '../../shared/useSpinDelay'
import { fetchAccount, type Account } from './api'
import { SignedIn } from './SignedIn'

type State = { status: 'loading' } | { status: 'failed' } | { status: 'loaded'; account: Account | null }

/** The account when signed in, otherwise that nobody is. */
export function HomePage() {
  const [state, setState] = useState<State>({ status: 'loading' })
  const showSkeleton = useSpinDelay(state.status === 'loading')

  const load = useCallback(() => {
    setState({ status: 'loading' })
    fetchAccount().then(
      (account) => setState({ status: 'loaded', account }),
      () => setState({ status: 'failed' }),
    )
  }, [])

  useEffect(load, [load])

  return (
    <Page>
      {state.status === 'loading' && <Skeleton visible={showSkeleton} />}
      {state.status === 'failed' && (
        <>
          <p role="alert" className="mb-6 text-danger">
            Could not load the page.
          </p>
          <Button onClick={load}>Try again</Button>
        </>
      )}
      {state.status === 'loaded' &&
        (state.account ? (
          <SignedIn account={state.account} onLoggedOut={() => setState({ status: 'loaded', account: null })} />
        ) : (
          <h1 className="text-2xl font-semibold">You are signed out</h1>
        ))}
    </Page>
  )
}

/** Same heights as the signed in page: title, email and button. Takes its space even while invisible. */
function Skeleton({ visible }: { visible: boolean }) {
  return (
    <div aria-hidden="true" className={visible ? 'animate-pulse' : 'invisible'}>
      <div className="h-8 w-48 rounded bg-san-marino-100" />
      <div className="mt-3 mb-6 h-6 rounded bg-san-marino-100" />
      <div className="h-11 rounded-md bg-san-marino-100" />
    </div>
  )
}
