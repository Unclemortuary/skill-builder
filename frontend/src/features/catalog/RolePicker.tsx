import { fetchRoles, type RoleOrStack } from './api'
import { CatalogPicker } from './CatalogPicker'

type Props = {
  /** Roles that are not offered. */
  excludedIds: string[]
  onPick: (role: RoleOrStack) => void
}

export function RolePicker({ excludedIds, onPick }: Props) {
  return (
    <CatalogPicker
      label="Add a role"
      placeholder="Choose a role"
      loadFailure="Could not load the roles."
      fetchItems={fetchRoles}
      excludedIds={excludedIds}
      onPick={onPick}
    />
  )
}
