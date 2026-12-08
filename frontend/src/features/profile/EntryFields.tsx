import type { Entry, Level } from './api'
import { LEVEL_NAMES } from './levels'

const FIELD =
  'h-11 w-full rounded-md border border-san-marino-300 bg-white px-3 focus-visible:outline-2 focus-visible:outline-san-marino-800'

export function EntryFields({ entry, onChange }: { entry: Entry; onChange: (entry: Entry) => void }) {
  return (
    // Stacked on a narrow screen, so that each field gets the whole width
    <div className="flex flex-col gap-3 sm:flex-row">
      <label className="sm:max-w-64 sm:flex-1">
        <span className="mb-1 block text-sm font-medium">Level</span>
        <select
          value={entry.level}
          onChange={(event) => onChange({ ...entry, level: event.target.value as Level })}
          className={FIELD}
        >
          {Object.entries(LEVEL_NAMES).map(([level, name]) => (
            <option key={level} value={level}>
              {name}
            </option>
          ))}
        </select>
      </label>
      <label className="sm:max-w-64 sm:flex-1">
        <span className="mb-1 block text-sm font-medium">Years</span>
        <input
          type="number"
          inputMode="numeric"
          min={0}
          max={50}
          value={entry.years}
          onChange={(event) => onChange({ ...entry, years: event.target.value })}
          className={FIELD}
        />
      </label>
    </div>
  )
}
