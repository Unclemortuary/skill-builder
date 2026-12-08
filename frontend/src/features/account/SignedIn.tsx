import { useState } from 'react'
import { Button } from '../../shared/Button'
import { logOut, type Account } from './api'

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
    <>
      <h1 className="text-2xl font-semibold">You are signed in</h1>
      <p className="mt-3 mb-6 break-all">{account.email}</p>
      <Button loading={leaving} onClick={leave}>
        Log out
      </Button>
      {failed && (
        <p role="alert" className="mt-3 text-sm text-danger">
          Could not log out. Try again.
        </p>
      )}
    </>
  )
}
