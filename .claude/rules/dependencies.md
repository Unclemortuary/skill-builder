---
paths:
  - "pom.xml"
  - "src/main/java/**/*.java"
---

# Dependencies

Read `spec/architecture/stack.md` before adding a dependency. It decides what is used.

- Use the Boot 4 starter names: `spring-boot-starter-webmvc` (not `-web`) and `spring-boot-starter-flyway`. Flyway also needs `flyway-database-postgresql`.
- Boot 4 uses Jackson 3: import `tools.jackson.databind`. Annotations are still in `com.fasterxml.jackson.annotation`.
- Let the Boot BOM manage versions. Pin only what it does not manage, such as `anthropic-java` and `commons-text`.
- For code that calls the Anthropic SDK, load the `claude-api` skill.

## Anti-Patterns

- **The Version Pinner** — overriding managed dependency versions without cause. One override can break transitive alignment across the entire BOM
