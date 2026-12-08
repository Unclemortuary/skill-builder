import { fetchStacks, type RoleOrStack } from './api'
import { CatalogPicker } from './CatalogPicker'

type Props = {
  /** Stacks that are not offered. */
  excludedIds: string[]
  onPick: (stack: RoleOrStack) => void
}

export function StackPicker({ excludedIds, onPick }: Props) {
  return (
    <CatalogPicker
      label="Add a stack"
      placeholder="Choose a stack"
      loadFailure="Could not load the stacks."
      fetchItems={fetchStacks}
      excludedIds={excludedIds}
      onPick={onPick}
    />
  )
}
