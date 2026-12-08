/** Stands for a title and a list while they load. Takes its space even while invisible. */
export function Skeleton({ visible }: { visible: boolean }) {
  return (
    <div aria-hidden="true" className={visible ? 'animate-pulse' : 'invisible'}>
      <div className="mb-6 h-8 w-48 rounded bg-san-marino-100" />
      <div className="h-24 max-w-control rounded-md bg-san-marino-100" />
      <div className="mt-3 h-24 max-w-control rounded-md bg-san-marino-100" />
    </div>
  )
}
