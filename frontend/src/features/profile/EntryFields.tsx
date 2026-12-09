import type { Entry, Level } from './api'
import { LEVEL_NAMES } from './levels'

export function EntryFields({ entry, onChange }: { entry: Entry; onChange: (entry: Entry) => void }) {
  return (
    <div className="space-y-3">
      <label className="block">
        <span className="mb-1 block text-sm font-medium">Level</span>
        <select
          value={entry.level}
          onChange={(event) => onChange({ ...entry, level: event.target.value as Level })}
          className="select w-full"
        >
          {Object.entries(LEVEL_NAMES).map(([level, name]) => (
            <option key={level} value={level}>
              {name}
            </option>
          ))}
        </select>
      </label>
      <label className="block">
        <span className="mb-1 block text-sm font-medium">Years</span>
        <input
          type="number"
          inputMode="numeric"
          min={0}
          max={50}
          value={entry.years}
          onChange={(event) => onChange({ ...entry, years: event.target.value })}
          className="input w-full"
        />
      </label>
    </div>
  )
}
