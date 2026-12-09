import { useEffect, useId, useRef, useState } from 'react'
import { fetchSkills, type CatalogSkill, type Skill } from './api'
import { Loaded } from './Loaded'

type Props = {
  /** Skills that are not offered. */
  excludedIds: number[]
  onPick: (skill: Skill) => void
}

/** Choosing skills from the catalog, a skill's sub-skills in a column next to it. */
export function SkillPicker({ excludedIds, onPick }: Props) {
  return (
    <Loaded loadFailure="Could not load the skills." fetchItems={fetchSkills}>
      {(skills) => <Columns skills={skills} excludedIds={excludedIds} onPick={onPick} />}
    </Loaded>
  )
}

function Columns({ skills, excludedIds, onPick }: Props & { skills: CatalogSkill[] }) {
  const [open, setOpen] = useState(false)
  /** The skills opened one after the other, each showing its sub-skills in the next column. */
  const [path, setPath] = useState<number[]>([])
  const panelId = useId()
  const picker = useRef<HTMLDivElement>(null)

  // A click anywhere else closes the columns
  useEffect(() => {
    if (!open) return
    const closeOutside = (event: PointerEvent) => {
      if (!picker.current?.contains(event.target as Node)) setOpen(false)
    }
    document.addEventListener('pointerdown', closeOutside)
    return () => document.removeEventListener('pointerdown', closeOutside)
  }, [open])

  const childrenOf = (parentId: number | null) => skills.filter((skill) => skill.parentId === parentId)
  // A skill stays in its column while it or one of its sub-skills can still be picked
  const offered = (skill: CatalogSkill): boolean =>
    !excludedIds.includes(skill.id) || childrenOf(skill.id).some(offered)
  const offeredChildren = (parentId: number | null) => childrenOf(parentId).filter(offered)

  // An opened skill whose sub-skills have all been picked closes, and so do the ones after it
  const openPath: CatalogSkill[] = []
  for (const id of path) {
    const skill = skills.find((each) => each.id === id)
    if (!skill || skill.parentId !== (openPath.at(-1)?.id ?? null) || offeredChildren(skill.id).length === 0) break
    openPath.push(skill)
  }
  const columns = [null, ...openPath].map((parent) => ({ parent, skills: offeredChildren(parent?.id ?? null) }))

  return (
    <div
      ref={picker}
      onKeyDown={(event) => {
        if (event.key === 'Escape') setOpen(false)
      }}
      className="relative max-w-control"
    >
      <span className="mb-1 block text-sm font-medium">Add a skill</span>
      <button
        type="button"
        aria-expanded={open}
        aria-controls={panelId}
        onClick={() => setOpen(!open)}
        className="select w-full cursor-pointer text-start"
      >
        Choose a skill
      </button>
      {open && (
        // Over the content below, at least as wide as the field
        <div
          id={panelId}
          // Kept steady and on top while the items below animate (see theme.css)
          style={{ viewTransitionName: 'skill-picker' }}
          className="absolute top-full left-0 z-20 mt-2 w-full max-w-[calc(100vw-3rem)] rounded-box border border-base-300 bg-base-200 shadow-xl transition-[opacity,translate] duration-150 starting:-translate-y-1 starting:opacity-0 sm:w-max sm:min-w-full"
        >
          <div className="flex items-center justify-between gap-3 border-b border-base-300 px-3">
            <nav aria-label="Skill path" className="breadcrumbs min-w-0 text-sm">
              <ul>
                <li>
                  <button type="button" className="cursor-pointer" onClick={() => setPath([])}>
                    All skills
                  </button>
                </li>
                {openPath.map((skill, index) => (
                  <li key={skill.id}>
                    <button
                      type="button"
                      className="cursor-pointer"
                      onClick={() => setPath(openPath.slice(0, index + 1).map((each) => each.id))}
                    >
                      {skill.name}
                    </button>
                  </li>
                ))}
              </ul>
            </nav>
            <button type="button" className="btn btn-ghost btn-sm shrink-0 hover:bg-base-300" onClick={() => setOpen(false)}>
              Done
            </button>
          </div>
          <div className="flex overflow-x-auto">
            {columns.map(({ parent, skills: shown }, index) => (
              // Only the last column fits a narrow screen, the path above leads back
              <div
                key={parent?.id ?? 'top'}
                className={`w-full shrink-0 border-base-300 sm:w-60 sm:border-r ${index < columns.length - 1 ? 'max-sm:hidden' : ''}`}
              >
                {parent && !excludedIds.includes(parent.id) && (
                  <div className="flex items-center justify-between gap-2 border-b border-base-300 px-4 py-2">
                    <span className="truncate text-sm font-semibold">{parent.name}</span>
                    <button
                      type="button"
                      aria-label={`Add ${parent.name}`}
                      className="btn btn-xs btn-primary shrink-0"
                      onClick={() => onPick(parent)}
                    >
                      Add
                    </button>
                  </div>
                )}
                <ul className="menu max-h-72 w-full flex-nowrap overflow-y-auto">
                  {shown.map((skill) => {
                    const opens = offeredChildren(skill.id).length > 0
                    return (
                      <li key={skill.id}>
                        {opens ? (
                          <button
                            type="button"
                            aria-expanded={openPath[index]?.id === skill.id}
                            className={`justify-between ${openPath[index]?.id === skill.id ? 'menu-active' : ''}`}
                            onClick={() => setPath([...openPath.slice(0, index).map((each) => each.id), skill.id])}
                          >
                            <span className="truncate">{skill.name}</span>
                            <span aria-hidden="true">›</span>
                          </button>
                        ) : (
                          <button type="button" className="justify-between" onClick={() => onPick(skill)}>
                            <span className="truncate">{skill.name}</span>
                            <span aria-hidden="true" className="text-base-content/50">
                              +
                            </span>
                          </button>
                        )}
                      </li>
                    )
                  })}
                </ul>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  )
}
