import { fetchSkills, type Skill } from './api'
import { CatalogPicker } from './CatalogPicker'

type Props = {
  /** Skills that are not offered. */
  excludedIds: number[]
  onPick: (skill: Skill) => void
}

/** Choosing one skill from the catalog. */
export function SkillPicker({ excludedIds, onPick }: Props) {
  return (
    <CatalogPicker
      label="Add a skill"
      placeholder="Choose a skill"
      loadFailure="Could not load the skills."
      fetchItems={fetchSkills}
      excludedIds={excludedIds}
      onPick={onPick}
    />
  )
}
