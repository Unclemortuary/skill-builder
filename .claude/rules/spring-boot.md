---
paths:
  - "src/main/java/**/*.java"
---

# Spring Boot in this project

Read `spec/architecture/structure.md` before adding or moving a class. It decides where code goes. This rule covers how to write it. If something does not fit the structure, ask before creating a new package.

## Visibility and boundaries

- Make classes package-private by default. Make public only what another feature uses: services, records and events. This is what lets the compiler enforce the feature boundaries.
- Repositories and controllers stay package-private.
- Controllers take the user from `@AuthenticationPrincipal Jwt` and pass the id to the service, so no feature imports `account`.

## Transactions and LLM calls

Never call an agent from a `@Transactional` method. Virtual threads make waiting cheap, but a transaction holds a pooled database connection for as long as the model takes to answer.

## Profile changes and the progress log

`ProgressLogListener` handles `ProfileChanged` with a plain `@EventListener`. `@TransactionalEventListener` or `@Async` would write the log outside the profile transaction, so the two could disagree.

## Server-sent events

- Give `SseEmitter` an explicit timeout. The Tomcat default of 30 seconds can cut off an agent run.
- The controller owns the emitter. The agent reports results through a callback and uses no web types.
- Send each result as it arrives, so the user keeps a partial draft if the model fails midway.

## Configuration

```yaml
spring:
  threads:
    virtual:
      enabled: true
```

- Bind settings to `@ConfigurationProperties` records in the feature that uses them, and enable `@ConfigurationPropertiesScan`. Do not use `@Value`.
- Read secrets (API key, JWT key) from environment variables. `application.yaml` is committed.
- Add a profile only when behaviour has to differ, such as local login links.

## Local database

- Add `spring-boot-docker-compose` (runtime scope, optional). It connects to the database in `compose.yaml`, so local runs need no `spring.datasource.*`.
- With the `postgres:18` image, mount the volume at `/var/lib/postgresql`, not `/var/lib/postgresql/data`.

## Anti-Patterns

- **The Scattered Value** — `@Value` annotations spread across services instead of `@ConfigurationProperties` records. Makes configuration undiscoverable and unvalidatable
- **The Profile Explosion** — profiles for `dev`, `staging`, `qa`, `uat`, `preprod`, `prod`. Use env vars for per-deployment values; profiles for fundamentally different behavior
- **The Silent Override** — `spring.main.allow-bean-definition-overriding=true` hides wiring errors. Fix the duplicate bean instead
- **The Eager Excluder** — excluding auto-configuration to "simplify" without understanding why it activated. Run `--debug` first
- **The Orphaned Scanner** — `@ComponentScan` with custom base packages bypassing root-package convention. Causes subtle scanning gaps