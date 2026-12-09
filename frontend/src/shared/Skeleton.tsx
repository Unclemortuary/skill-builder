/** Stands for a title and a list while they load. Takes its space even while invisible. */
export function Skeleton({ visible }: { visible: boolean }) {
  return (
    <div aria-hidden="true" className={visible ? undefined : 'invisible'}>
      <div className="skeleton mb-6 h-8 w-48" />
      <div className="skeleton h-24 max-w-control" />
      <div className="skeleton mt-3 h-24 max-w-control" />
    </div>
  )
}
