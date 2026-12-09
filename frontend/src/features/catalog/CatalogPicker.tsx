import { Loaded } from './Loaded'

type Item = { id: number | string; name: string }

type Props<T extends Item> = {
  label: string
  placeholder: string
  loadFailure: string
  /** Must stay the same function between renders. */
  fetchItems: () => Promise<T[]>
  /** Items that are not offered. */
  excludedIds: T['id'][]
  onPick: (item: T) => void
}

/** Choosing one item of a catalog list. */
export function CatalogPicker<T extends Item>({ label, placeholder, loadFailure, fetchItems, excludedIds, onPick }: Props<T>) {
  return (
    <Loaded loadFailure={loadFailure} fetchItems={fetchItems}>
      {(items) => (
        <label className="block max-w-control">
          <span className="mb-1 block text-sm font-medium">{label}</span>
          <select
            value=""
            onChange={(event) => {
              const picked = items.find((item) => String(item.id) === event.target.value)
              if (picked) onPick(picked)
            }}
            className="select w-full"
          >
            <option value="" disabled>
              {placeholder}
            </option>
            {items
              .filter((item) => !excludedIds.includes(item.id))
              .map((item) => (
                <option key={item.id} value={item.id}>
                  {item.name}
                </option>
              ))}
          </select>
        </label>
      )}
    </Loaded>
  )
}
