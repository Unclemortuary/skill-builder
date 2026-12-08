import { useState } from 'react'
import { Button } from '../../shared/Button'
import { logOut, type Account } from './api'

/** Who is signed in, and the way out. */
export function SignedIn({ account, onLoggedOut }: { account: Account; onLoggedOut: () => void }) {
  const [leaving, setLeaving] = useState(false)
  const [failed, setFailed] = useState(false)

  async function leave() {
    setLeaving(true)
    setFailed(false)
    try {
      await logOut()
      onLoggedOut()
    } catch {
      setFailed(true)
      setLeaving(false)
    }
  }

  return (
    <div className="flex min-w-0 items-center gap-3 text-sm">
      {failed && (
        <p role="alert" className="text-danger">
          Could not log out. Try again.
        </p>
      )}
      <p className="min-w-0 truncate">{account.email}</p>
      <div className="shrink-0">
        <Button variant="secondary" loading={leaving} onClick={leave}>
          Log out
        </Button>
      </div>
    </div>
  )
}
