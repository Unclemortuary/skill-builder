import { useEffect, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router'
import { Button } from '../../shared/Button'
import { Page } from '../../shared/Page'
import { Spinner } from '../../shared/Spinner'
import { useSpinDelay } from '../../shared/useSpinDelay'
import { signInOnce } from './api'

/** Where a login link leads. Signs in as soon as it opens. */
export function ConfirmPage() {
  const [searchParams] = useSearchParams()
  const token = searchParams.get('token') ?? ''
  const navigate = useNavigate()
  const [problem, setProblem] = useState<'link' | 'server'>()
  const showSpinner = useSpinDelay(!problem)

  useEffect(() => {
    let left = false
    signInOnce(token).then(
      (signedIn) => {
        if (left) return
        // Replacing keeps the used link out of the back button's history
        if (signedIn) navigate('/', { replace: true })
        else setProblem('link')
      },
      () => {
        if (!left) setProblem('server')
      },
    )
    return () => {
      left = true
    }
  }, [token, navigate])

  return (
    <Page>
      {!problem && (
        <div role="status" className="flex h-8 items-center gap-3 text-base-content/70">
          {showSpinner && (
            <>
              <Spinner />
              Signing you in
            </>
          )}
        </div>
      )}
      {problem === 'link' && (
        <div role="alert">
          <h1 className="text-2xl font-semibold">This link no longer works</h1>
        </div>
      )}
      {problem === 'server' && (
        <>
          <div role="alert" className="mb-6">
            <h1 className="text-2xl font-semibold">Could not sign you in</h1>
          </div>
          <Button onClick={() => window.location.reload()}>Try again</Button>
        </>
      )}
    </Page>
  )
}
