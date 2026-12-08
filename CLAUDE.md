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
</example>

# Architecture and testing
Enforce TDD - write the tests before the implementation.

Tests should not depend on each other, they also should not depend on execution order.

Frontend should not be covered by the unit tests

Skip exotic test cases and focus on real blockers

<example>
<context>
    Account creation feature when user submits an email. Agent performs code review to find integration bugs
</context>

<anti-pattern>
    Agent reports: A rare invisible character (NUL) in an email causes a server error instead of a normal rejection.
</anti-pattern>

<best-practice>
    Agent reports: Blank page lockout (the serious one): a stale or invalid login cookie blocks every page, including sign-in, for up to 7 days. 
</best-practice>
</example>

# User facing messages
Never expose implementation details and rules to UI
<example>
<context>
    Sign in page markup implementation
</context>

<anti-pattern>
    Paragraph text: Enter your email. If you are new, this creates your account.
</anti-pattern>

<best-practice>
    Paragraph text: Enter your email.
</best-practice>
</example>


# Issues
When creating or refining a feature issue, follow `.github/ISSUE_TEMPLATE/feature.md`.