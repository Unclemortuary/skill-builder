---
paths:
  - "frontend/src/**/*.{ts,tsx}"
---

# Structure

```
frontend/src/
├── App.tsx        # routes
├── api/           # HTTP and SSE clients
├── shared/        # code with no feature knowledge (e.g. a Button)
└── features/<name>/
    └── index.ts   # what other features may use
```

- Keep a feature's components, hooks, types and utilities inside it. Create subfolders only when there are files to put in them.
- Import from another feature only through its `index.ts`, e.g. `SkillPicker` from `features/catalog`.
- `shared/` and `api/` never import from `features/`.
- Features must not import each other in a cycle.

# Loading states

- Disable the triggering control as soon as a request starts (use `loading`, not the delayed flag), to prevent double submits.
- Loading data into a page: show a skeleton that matches the size of the content.
- Waiting on an action: show a spinner that doesn't move surrounding content.
- Delay spinners and skeletons with `useSpinDelay` (check for existing hook or write your own), so fast responses don't flash. Reserve the space during the delay too.
