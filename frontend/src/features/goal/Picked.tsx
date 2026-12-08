type Props<Id> = {
  items: { id: Id; name: string }[]
  onRemove: (id: Id) => void
}

/** What has been picked from one picker, each with a way to take it back. */
export function Picked<Id extends number | string>({ items, onRemove }: Props<Id>) {
  if (items.length === 0) return null

  return (
    <ul className="mt-2 flex flex-wrap gap-2">
      {items.map((item) => (
        <li
          key={item.id}
          className="flex items-center gap-1 rounded-full border border-san-marino-200 bg-san-marino-50 py-1 pr-1 pl-3 text-sm"
        >
          {item.name}
          <button
            type="button"
            aria-label={`Remove ${item.name}`}
            onClick={() => onRemove(item.id)}
            className="size-6 cursor-pointer rounded-full hover:bg-san-marino-200 focus-visible:outline-2 focus-visible:outline-san-marino-800 disabled:cursor-wait"
          >
            <span aria-hidden="true">×</span>
          </button>
        </li>
      ))}
    </ul>
  )
}
