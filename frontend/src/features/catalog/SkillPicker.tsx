import { useCallback, useEffect, useState } from 'react'
import { Button } from '../../shared/Button'
import { useSpinDelay } from '../../shared/useSpinDelay'
import { fetchSkills, type Skill } from './api'

type State = { status: 'loading' } | { status: 'failed' } | { status: 'loaded'; skills: Skill[] }

type Props = {
  /** Skills that are not offered. */
  excludedIds: number[]
  onPick: (skill: Skill) => void
}

/** Choosing one skill from the catalog. */
export function SkillPicker({ excludedIds, onPick }: Props) {
  const [state, setState] = useState<State>({ status: 'loading' })
  const showSkeleton = useSpinDelay(state.status === 'loading')

  const load = useCallback(() => {
    setState({ status: 'loading' })
    fetchSkills().then(
      (skills) => setState({ status: 'loaded', skills }),
      () => setState({ status: 'failed' }),
    )
  }, [])

  useEffect(load, [load])

  if (state.status === 'loading') {
    return (
      <div aria-hidden="true" className={showSkeleton ? 'animate-pulse' : 'invisible'}>
        <div className="h-17 rounded-md bg-san-marino-100" />
      </div>
    )
  }

  if (state.status === 'failed') {
    return (
      <>
        <p role="alert" className="mb-3 text-sm text-danger">
          Could not load the skills.
        </p>
        <Button variant="secondary" onClick={load}>
          Try again
        </Button>
      </>
    )
  }

  return (
    <label className="block">
      <span className="mb-1 block text-sm font-medium">Add a skill</span>
      <select
        value=""
        onChange={(event) => {
          const picked = state.skills.find((skill) => skill.id === Number(event.target.value))
          if (picked) onPick(picked)
        }}
        className="h-11 w-full rounded-md border border-san-marino-300 bg-white px-3 focus-visible:outline-2 focus-visible:outline-san-marino-800"
      >
        <option value="" disabled>
          Choose a skill
        </option>
        {state.skills
          .filter((skill) => !excludedIds.includes(skill.id))
          .map((skill) => (
            <option key={skill.id} value={skill.id}>
              {skill.name}
            </option>
          ))}
      </select>
    </label>
  )
}
