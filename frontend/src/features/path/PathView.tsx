import type { Group } from './api'

/** The groups of a learning path, each skill with a dot that shows whether it is learned. */
export function PathView({ groups }: { groups: Group[] }) {
  return (
    <div className="space-y-8">
      {groups.map((group) => (
        <section key={group.id}>
          <h2 className="mb-3 text-lg font-semibold">{group.name}</h2>
          <ul className="space-y-3">
            {group.steps.map((step) => (
              <li key={step.skillId} className="flex items-center gap-3 rounded-md border border-san-marino-200 p-4">
                <span
                  role="img"
                  aria-label={step.learned ? 'Learned' : 'To learn'}
                  className={`size-3 shrink-0 rounded-full ${step.learned ? 'bg-learned' : 'bg-unlearned'}`}
                />
                <h3 className="font-semibold">{step.name}</h3>
              </li>
            ))}
          </ul>
        </section>
      ))}
    </div>
  )
}
