import { Button } from '../../shared/Button'
import type { GoalSkill } from './api'

type Props = {
  skills: GoalSkill[]
  /** Offered for the skills that no other skill of the list needs. */
  onRemove?: (skillId: number) => void
}

/** The skills of a goal, each with the skills that need it. */
export function SkillList({ skills, onRemove }: Props) {
  const names = new Map(skills.map((skill) => [skill.skillId, skill.name]))

  return (
    <section className="mt-8 max-w-control">
      <h2 className="mb-3 text-lg font-semibold">Skills you need</h2>
      <ul className="space-y-3">
        {skills.map((skill) => {
          // Skills that have been removed from the list no longer count
          const neededFor = skill.mandatoryFor.filter((id) => names.has(id))
          return (
            <li
              key={skill.skillId}
              style={{ viewTransitionName: `need-${skill.skillId}` }}
              className="flex items-center justify-between gap-3 card card-border border-base-300 bg-base-200 p-5"
            >
              <div>
                <h3 className="font-semibold">{skill.name}</h3>
                {neededFor.length > 0 && (
                  <p className="text-sm text-base-content/70">
                    Needed for {neededFor.map((id) => names.get(id)).join(', ')}
                  </p>
                )}
              </div>
              {onRemove && neededFor.length === 0 && (
                <div className="shrink-0">
                  <Button variant="secondary" onClick={() => onRemove(skill.skillId)}>
                    Remove
                  </Button>
                </div>
              )}
            </li>
          )
        })}
      </ul>
    </section>
  )
}
