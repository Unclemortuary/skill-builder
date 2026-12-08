import { useCallback, useEffect, useState } from 'react'
import { BrowserRouter, Navigate, Route, Routes, useNavigate } from 'react-router'
import { ConfirmPage, HomePage } from './features/account'
import { fetchGoal, GoalPage } from './features/goal'
import { LearningPage } from './features/learning'
import { fetchPath } from './features/path'
import { fetchProfileSkills, ProfilePage } from './features/profile'
import { Button } from './shared/Button'
import { MenuLayout } from './shared/MenuLayout'
import { Skeleton } from './shared/Skeleton'
import { TextLink } from './shared/TextLink'
import { useSpinDelay } from './shared/useSpinDelay'

export default function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/login/confirm" element={<ConfirmPage />} />
        <Route
          path="/*"
          element={
            <HomePage>
              <Steps />
            </HomePage>
          }
        />
      </Routes>
    </BrowserRouter>
  )
}

/** What has been saved so far, which decides the pages that are open. */
type Progress = { hasSkills: boolean; hasGoal: boolean }

type State = { status: 'loading' } | { status: 'failed' } | { status: 'loaded'; progress: Progress }

/** The pages of the signed-in user, in the order they are meant to be done: My skills, Goal, Learning. */
function Steps() {
  const [state, setState] = useState<State>({ status: 'loading' })
  const showSkeleton = useSpinDelay(state.status === 'loading')
  const navigate = useNavigate()

  const load = useCallback(() => {
    setState({ status: 'loading' })
    Promise.all([fetchProfileSkills(), fetchGoal()]).then(
      ([skills, goal]) =>
        setState({ status: 'loaded', progress: { hasSkills: skills.length > 0, hasGoal: goal !== null } }),
      () => setState({ status: 'failed' }),
    )
  }, [])

  useEffect(load, [load])

  const saved = useCallback((change: Partial<Progress>) => {
    setState((current) =>
      current.status === 'loaded' ? { ...current, progress: { ...current.progress, ...change } } : current,
    )
  }, [])
  const setHasSkills = useCallback((hasSkills: boolean) => saved({ hasSkills }), [saved])

  if (state.status !== 'loaded') {
    return (
      // The empty menu keeps its space, so the content does not move once it appears
      <MenuLayout items={[]}>
        {state.status === 'loading' ? (
          <Skeleton visible={showSkeleton} />
        ) : (
          <>
            <p role="alert" className="mb-6 text-danger">
              Could not load the page.
            </p>
            <Button onClick={load}>Try again</Button>
          </>
        )}
      </MenuLayout>
    )
  }

  const { hasSkills, hasGoal } = state.progress
  // A goal stays within reach even if every skill is removed afterwards
  const goalOpen = hasSkills || hasGoal

  return (
    <MenuLayout
      items={[
        { path: '/skills', name: 'My skills', enabled: true },
        { path: '/goal', name: 'Goal', enabled: goalOpen },
        { path: '/learning', name: 'Learning', enabled: hasGoal },
      ]}
    >
      {/* These pages are handed what they read from features that they must not import */}
      <Routes>
        {/* Replacing keeps this address out of the back button's history */}
        <Route
          path="/"
          element={<Navigate replace to={!hasSkills ? '/skills' : !hasGoal ? '/goal' : '/learning'} />}
        />
        <Route
          path="/skills"
          element={
            <ProfilePage
              fetchPath={fetchPath}
              onHasSkills={setHasSkills}
              // With a goal already set, there is no next step to move on to
              onFirstSkillsSaved={hasGoal ? undefined : () => navigate('/goal')}
            />
          }
        />
        <Route
          path="/goal"
          element={
            goalOpen ? (
              <GoalPage
                fetchProfileSkills={fetchProfileSkills}
                onFirstGoalSaved={() => {
                  saved({ hasGoal: true })
                  navigate('/learning')
                }}
              />
            ) : (
              <Locked
                title="Goal"
                text="Let's get to know you first. Add your skills, then we can set your goal."
                missing={{ path: '/skills', name: 'My skills' }}
              />
            )
          }
        />
        <Route
          path="/learning"
          element={
            hasGoal ? (
              <LearningPage />
            ) : hasSkills ? (
              <Locked
                title="Learning"
                text="One more step! Set your goal to see your learning path."
                missing={{ path: '/goal', name: 'Goal' }}
              />
            ) : (
              <Locked
                title="Learning"
                text="Let's get to know you first. Add your skills and set a goal to see your learning path."
                missing={{ path: '/skills', name: 'My skills' }}
              />
            )
          }
        />
      </Routes>
    </MenuLayout>
  )
}

type LockedProps = { title: string; text: string; missing: { path: string; name: string } }

/** Stands for a page whose earlier steps are not done, and leads to the first of them. */
function Locked({ title, text, missing }: LockedProps) {
  return (
    <>
      <h1 className="mb-6 text-2xl font-semibold">{title}</h1>
      <p className="mb-3">{text}</p>
      <TextLink to={missing.path}>Go to {missing.name}</TextLink>
    </>
  )
}
