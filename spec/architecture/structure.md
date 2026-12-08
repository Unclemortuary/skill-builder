# Structure

Package by feature, with thin layers inside each feature. Feature packages are flat, without `service/` or `repository/` subpackages, so package-private visibility works.

## Folders

```
skill-builder/
├── pom.xml, mvnw, compose.yaml
├── scripts/login-link.sh               # local login link, no real email
├── src/main/java/com/skillbuilder/
│   ├── SkillBuilderApplication.java
│   ├── account/
│   │   ├── SecurityConfig.java         # one-time token, JWT cookie, CSRF
│   │   ├── JwtCookie.java              # issue, read, clear
│   │   ├── LoginLinkSender.java
│   │   ├── AccountController.java      # current user
│   │   ├── AccountService.java         # creates and loads accounts
│   │   ├── AccountRepository.java
│   │   ├── Account.java
│   │   └── AccountProperties.java      # settings: app URL, JWT key, cookie, link file
│   ├── catalog/                        # read-only, in memory, no tables
│   │   ├── SkillCatalog.java           # skills tree, parent closure
│   │   ├── RoleStackMatcher.java       # hand-written maps, fuzzy match
│   │   ├── Skill.java
│   │   └── CatalogController.java      # feeds the pickers
│   ├── profile/
│   │   ├── ProfileController.java      # CRUD, and SSE for extraction
│   │   ├── ProfileService.java         # merge, publishes ProfileChanged
│   │   ├── ProfileAgent.java           # text/PDF to draft, saves nothing
│   │   ├── UserSkillRepository.java
│   │   ├── UserSkill.java
│   │   └── ProfileChanged.java
│   ├── goal/
│   │   ├── GoalController.java
│   │   ├── GoalService.java            # not empty, mandatory skills stay
│   │   ├── GoalAgent.java              # project description to skills
│   │   ├── GoalRepository.java
│   │   └── Goal.java
│   ├── path/                           # computed on the fly, no tables
│   │   ├── PathController.java
│   │   ├── PathService.java            # loads goal and profile
│   │   ├── PathCalculator.java         # pure: diff, groups, ordering
│   │   └── LearningPath.java
│   ├── learning/
│   │   ├── LearningController.java
│   │   ├── LearningService.java        # tick, untick, materials cache
│   │   ├── ProgressLogListener.java    # only writer of the log
│   │   ├── MaterialsAgent.java         # web search
│   │   ├── ProgressLogRepository.java
│   │   └── MaterialRepository.java
│   ├── llm/
│   │   ├── AnthropicConfig.java        # model, timeout, limited retry
│   │   └── AgentRunner.java            # shared tool-use loop
│   └── web/
│       ├── ApiExceptionHandler.java    # ProblemDetail
│       └── SpaForwardController.java
├── src/main/resources/
│   ├── application.yaml
│   ├── catalog/                        # skills.json, roles.json, stacks.json
│   └── db/migration/
├── src/test/java/com/skillbuilder/     # mirrors the packages above
└── frontend/                           # builds into target/classes/static
    └── src/
        ├── App.tsx                     # routes
        ├── api/                        # http.ts (CSRF), sse.ts
        └── features/
            ├── account/
            ├── catalog/                # SkillPicker
            ├── profile/
            ├── goal/
            ├── path/                   # PathView, used by Goal and Learning pages
            └── learning/
```

## Dependencies

```
learning ──> path ──> goal ────> catalog
    │          └────> profile ──> catalog
    └───────────────> profile
profile, goal, learning ──> llm
profile ┄┄ ProfileChanged event ┄┄> learning
```

## Rules

- Controllers handle HTTP and SSE, and never use repositories.
- Services own transactions and do not use HTTP types. A controller may call an agent directly when nothing is persisted.
- No LLM call inside a transaction.
- A feature uses only another feature's public services and records. Repositories are package-private.
- `profile` never imports `learning`. It publishes `ProfileChanged`, and a synchronous `@EventListener` in `learning` writes the progress log in the same transaction. Ticks go through `ProfileService`, so the listener is the only writer of the log.
- `PathCalculator` takes plain data and is tested without Spring or a database.
