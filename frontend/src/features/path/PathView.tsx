import { Spinner } from '../../shared/Spinner'
import { useSpinDelay } from '../../shared/useSpinDelay'
import type { Group, Step } from './api'

type Props = {
  groups: Group[]
  /** The step to highlight. */
  nextSkillId?: number
  /** Skills added in the skills profile. Their boxes cannot be changed here. */
  profileSkillIds: number[]
  /** The step whose box is being saved. */
  savingId?: number
  /** The step whose box could not be saved. */
  failedId?: number
  onToggle: (step: Step) => void
}

type StepsProps = Omit<Props, 'groups'>

/**
 * The groups of a learning path as a chain, each group a box with its skills inside, a skill's sub-skills
 * under it. Every skill has a box to tick once it is learned and a dot that shows whether it is.
 */
export function PathView({ groups, ...steps }: Props) {
  return (
    <ul className="timeline timeline-vertical max-md:timeline-compact">
      {groups.map((group, index) => {
        const done = group.steps.every((step) => step.learned)
        const current = group.steps.some((step) => step.skillId === steps.nextSkillId)
        const previousDone = index > 0 && groups[index - 1].steps.every((step) => step.learned)
        // Alternating sides, as one column on a narrow screen
        const side = index % 2 === 0 ? 'timeline-start' : 'timeline-end'
        return (
          <li key={group.id}>
            {index > 0 && <hr className={previousDone ? 'bg-success' : 'bg-base-300'} />}
            <div className="timeline-middle">
              <GroupMark done={done} current={current} />
            </div>
            <section
              className={`${side} card card-border mb-8 w-full max-w-md bg-base-200 p-5 ${current ? 'border-primary shadow-lg shadow-primary/10' : done ? 'border-success/40' : 'border-base-300'}`}
            >
              <div className="mb-3 flex items-baseline justify-between gap-3">
                <h3 className="text-lg font-semibold">{group.name}</h3>
                <span className="shrink-0 text-sm text-base-content/70">
                  {group.steps.filter((step) => step.learned).length} of {group.steps.length}
                </span>
              </div>
              <StepTree steps={group.steps} parentId={null} {...steps} />
            </section>
            {index < groups.length - 1 && <hr className={done ? 'bg-success' : 'bg-base-300'} />}
          </li>
        )
      })}
    </ul>
  )
}

/** The mark of a group on the chain: a tick once all is learned, filled while it holds the next skill. */
function GroupMark({ done, current }: { done: boolean; current: boolean }) {
  if (done) {
    return (
      <svg aria-hidden="true" viewBox="0 0 20 20" className="size-6 text-success" fill="currentColor">
        <path
          fillRule="evenodd"
          d="M10 18a8 8 0 1 0 0-16 8 8 0 0 0 0 16Zm3.86-9.86a.75.75 0 0 0-1.22-.88l-3.24 4.5-1.74-1.75a.75.75 0 1 0-1.06 1.06l2.36 2.37a.75.75 0 0 0 1.14-.09l3.76-5.21Z"
          clipRule="evenodd"
        />
      </svg>
    )
  }
  return (
    <span
      aria-hidden="true"
      className={`m-1 block size-4 rounded-full border-2 ${current ? 'border-primary bg-primary' : 'border-base-content/40 bg-base-100'}`}
    />
  )
}

/**
 * The steps of a group whose parent is `parentId`, each followed by its own sub-steps. A step whose parent
 * is not in the group starts the tree.
 */
function StepTree({ steps, parentId, ...props }: StepsProps & { steps: Step[]; parentId: number | null }) {
  const ids = new Set(steps.map((step) => step.skillId))
  const level = steps.filter((step) =>
    parentId === null ? step.parentId === null || !ids.has(step.parentId) : step.parentId === parentId,
  )
  if (level.length === 0) return null

  return (
    <ul className={parentId === null ? 'space-y-1' : 'mt-1 ml-4 space-y-1 border-l border-base-300 pl-3'}>
      {level.map((step) => (
        <li key={step.skillId}>
          <StepItem
            step={step}
            next={step.skillId === props.nextSkillId}
            fromProfile={step.learned && props.profileSkillIds.includes(step.skillId)}
            saving={step.skillId === props.savingId}
            failed={step.skillId === props.failedId}
            onToggle={() => props.onToggle(step)}
          />
          <StepTree steps={steps} parentId={step.skillId} {...props} />
        </li>
      ))}
    </ul>
  )
}

type StepProps = {
  step: Step
  next: boolean
  fromProfile: boolean
  saving: boolean
  failed: boolean
  onToggle: () => void
}

function StepItem({ step, next, fromProfile, saving, failed, onToggle }: StepProps) {
  const showSpinner = useSpinDelay(saving)
  const boxId = `step-${step.skillId}`
  const hintId = `${boxId}-hint`

  return (
    <div
      aria-current={next ? 'step' : undefined}
      className={`rounded-field px-3 py-2 ${next ? 'bg-primary/10 ring-1 ring-primary' : ''}`}
    >
      <div className="flex items-center gap-3">
        {/* The spinner takes the place of the box, so nothing moves */}
        <span className="relative grid size-5 shrink-0 place-items-center">
          <input
            id={boxId}
            type="checkbox"
            checked={step.learned}
            disabled={fromProfile || saving}
            aria-describedby={fromProfile ? hintId : undefined}
            onChange={onToggle}
            className={`checkbox checkbox-sm checkbox-success ${showSpinner ? 'opacity-0' : ''}`}
          />
          {showSpinner && (
            <span className="absolute inset-0 grid place-items-center">
              <Spinner />
            </span>
          )}
        </span>
        <span
          role="img"
          aria-label={step.learned ? 'Learned' : 'To learn'}
          className={`status shrink-0 ${step.learned ? 'status-success' : 'bg-base-content/40'}`}
        />
        <div className="min-w-0">
          <h4 className={`font-medium ${step.learned ? 'text-base-content/70' : ''}`}>
            <label htmlFor={boxId} className="cursor-pointer">
              {step.name}
            </label>
          </h4>
          {fromProfile && (
            <p id={hintId} className="text-sm text-base-content/70">
              Added in your skills profile
            </p>
          )}
        </div>
      </div>
      {failed && (
        <p role="alert" className="mt-2 text-sm text-error">
          Could not save your progress. Try again.
        </p>
      )}
    </div>
  )
}
