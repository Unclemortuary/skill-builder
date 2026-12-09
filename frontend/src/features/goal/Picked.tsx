type Props<Id> = {
  /** What was picked, such as 'role'. Keeps the items apart from those of other pickers. */
  kind: string
  items: { id: Id; name: string }[]
  onRemove: (id: Id) => void
}

/** What has been picked from one picker, each with a way to take it back. */
export function Picked<Id extends number | string>({ kind, items, onRemove }: Props<Id>) {
  if (items.length === 0) return null

  return (
    <ul className="mt-2 flex flex-wrap gap-2">
      {items.map((item) => (
        <li
          key={item.id}
          style={{ viewTransitionName: `${kind}-${item.id}` }}
          className="badge badge-lg badge-soft badge-secondary gap-1 pr-1"
        >
          {item.name}
          <button
            type="button"
            aria-label={`Remove ${item.name}`}
            onClick={() => onRemove(item.id)}
            className="btn btn-ghost btn-circle btn-xs disabled:cursor-wait"
          >
            <span aria-hidden="true">×</span>
          </button>
        </li>
      ))}
    </ul>
  )
}
