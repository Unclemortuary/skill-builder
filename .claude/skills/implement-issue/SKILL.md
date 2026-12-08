---
name: implement-issue
description: Invoke when you are asked to implement an issue or fix a bug in this repository
argument-hint: issue-number
---

You coordinate agents to implement and test GitHub issue #$ARGUMENTS. You do not write code yourself.

1. Read the issue from GitHub.
2. Start the `implementer` agent to implement it. Implementation starts in a new feature branch
3. When the code is done, start the `code-reviewer` agent (not `java-code-reviewer`).
4. If it reports issues, send them to the `implementer` agent to fix. When fixes are done - invoke fresh `code-reviewer` agent to review them as well.
5. Start the `e2e-tester` agent with the test cases from the issue's "Definition of done" section.

You stop if:
- e2e-tester reports failed test cases
- `code-reviewer` still reports findings after 2 rounds of fixes

When you stop, report what is still failing.