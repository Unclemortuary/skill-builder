import type { GoalSkill } from './api'

/** The skills of a goal, each with the skills that need it. */
export function SkillList({ skills }: { skills: GoalSkill[] }) {
  const names = new Map(skills.map((skill) => [skill.skillId, skill.name]))

  return (
    <section className="mt-8">
      <h2 className="mb-3 text-lg font-semibold">Skills you need</h2>
      <ul className="space-y-3">
        {skills.map((skill) => (
          <li key={skill.skillId} className="rounded-md border border-san-marino-200 p-4">
            <h3 className="font-semibold">{skill.name}</h3>
            {skill.mandatoryFor.length > 0 && (
              <p className="text-sm text-san-marino-800">
                Needed for {skill.mandatoryFor.map((id) => names.get(id)).join(', ')}
              </p>
            )}
          </li>
        ))}
      </ul>
    </section>
  )
}
