import { useCallback, useEffect, useState, type ReactNode } from 'react'
import { Button } from '../../shared/Button'
import { Page } from '../../shared/Page'
import { Skeleton } from '../../shared/Skeleton'
import { useSpinDelay } from '../../shared/useSpinDelay'
import { fetchAccount, type Account } from './api'
import { SignedIn } from './SignedIn'

type State = { status: 'loading' } | { status: 'failed' } | { status: 'loaded'; account: Account | null }

/** Shows the children to a signed in user, otherwise how to sign in. */
export function HomePage({ children }: { children: ReactNode }) {
  const [state, setState] = useState<State>({ status: 'loading' })
  const showSkeleton = useSpinDelay(state.status === 'loading')
  const account = state.status === 'loaded' ? state.account : null

  const load = useCallback(() => {
    setState({ status: 'loading' })
    fetchAccount().then(
      (account) => setState({ status: 'loaded', account }),
      () => setState({ status: 'failed' }),
    )
  }, [])

  useEffect(load, [load])

  return (
    <Page
      actions={
        account && <SignedIn account={account} onLoggedOut={() => setState({ status: 'loaded', account: null })} />
      }
    >
      {state.status === 'loading' && <Skeleton visible={showSkeleton} />}
      {state.status === 'failed' && (
        <>
          <p role="alert" className="mb-6 text-error">
            Could not load the page.
          </p>
          <Button onClick={load}>Try again</Button>
        </>
      )}
      {state.status === 'loaded' &&
        (account ? (
          children
        ) : (
          <>
            <h1 className="mb-4 text-2xl font-semibold">You are signed out</h1>
            <p className="text-base-content/70">
              To sign in, run <code>scripts/login-link.sh</code> with your email and open the link it prints.
            </p>
          </>
        ))}
    </Page>
  )
}
