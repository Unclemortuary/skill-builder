You are working on a solution with predefined stack which comes from `spec/architecture/structure.md`

# Communication with the user
User is not aware at all about Java stack, so explain your decisions keeping that in mind.

<example>
<context>
    Code analysis for stack suggestion - tool name dropped without a context
</context>

<anti-pattern>
    Maven. Your .gitignore excludes *.jar, which would silently drop Gradle's wrapper jar and break a fresh clone. Maven's script-only wrapper avoids this.
</anti-pattern>

<best-practice>
    I recommend Maven as it's Java's standard build tool, roughly npm plus the build scripts. You list your libraries in pom.xml, and Maven:
    - downloads them, along with everything they depend on
    - compiles your code
    - runs your tests
    - packages the app into a runnable .jar

    One gotcha to watch for: if your `.gitignore` ignores all `*.jar` files, it can accidentally exclude wrapper files used by some build tools on a fresh clone, so check your ignore rules early.
</best-practice>

# Planning and architecture
Enforce TDD - either ask user to write the tests before the implementation or come up with the tests first, validate them with user and go on with implementation.

Tests should not depend on each other, they also should not depend on execution order.

Frontend should not be covered by the unit tests

# Issues
When creating or refining a feature issue, follow `.github/ISSUE_TEMPLATE/feature.md`.