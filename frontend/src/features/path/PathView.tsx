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

/**
 * The groups of a learning path, each skill with a box to tick once it is learned and a dot that
 * shows whether it is.
 */
export function PathView({ groups, nextSkillId, profileSkillIds, savingId, failedId, onToggle }: Props) {
  return (
    <div className="space-y-8">
      {groups.map((group) => (
        <section key={group.id} className="max-w-control">
          <h3 className="mb-3 font-semibold text-san-marino-900">{group.name}</h3>
          <ul className="space-y-3">
            {group.steps.map((step) => (
              <StepItem
                key={step.skillId}
                step={step}
                next={step.skillId === nextSkillId}
                fromProfile={step.learned && profileSkillIds.includes(step.skillId)}
                saving={step.skillId === savingId}
                failed={step.skillId === failedId}
                onToggle={() => onToggle(step)}
              />
            ))}
          </ul>
        </section>
      ))}
    </div>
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
    <li
      aria-current={next ? 'step' : undefined}
      className={`rounded-md border p-4 ${next ? 'border-primary bg-san-marino-50 ring-1 ring-primary' : 'border-san-marino-200'}`}
    >
      <div className="flex items-center gap-3">
        {/* The spinner takes the place of the box, so nothing moves */}
        <span className="relative size-5 shrink-0">
          <input
            id={boxId}
            type="checkbox"
            checked={step.learned}
            disabled={fromProfile || saving}
            aria-describedby={fromProfile ? hintId : undefined}
            onChange={onToggle}
            className={`block size-5 cursor-pointer accent-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-san-marino-800 disabled:cursor-default ${showSpinner ? 'opacity-0' : ''}`}
          />
          {showSpinner && (
            <span className="absolute inset-0">
              <Spinner />
            </span>
          )}
        </span>
        <span
          role="img"
          aria-label={step.learned ? 'Learned' : 'To learn'}
          className={`size-3 shrink-0 rounded-full ${step.learned ? 'bg-learned' : 'bg-unlearned'}`}
        />
        <div>
          <h4 className="font-semibold">
            <label htmlFor={boxId}>{step.name}</label>
          </h4>
          {fromProfile && (
            <p id={hintId} className="text-sm text-san-marino-800">
              Added in your skills profile
            </p>
          )}
        </div>
      </div>
      {failed && (
        <p role="alert" className="mt-3 text-sm text-danger">
          Could not save your progress. Try again.
        </p>
      )}
    </li>
  )
}
