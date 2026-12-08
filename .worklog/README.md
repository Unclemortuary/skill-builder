# Work log

Record the decisions that shaped your solution, and why you made them. Pick real choices you had to weigh, not every small step. Judges and reviewers read this alongside your code, demo and agent files.

Keep it short: a few lines per field is enough. Don't put your name or other personal details in this file.

## Linking decisions to your git history

Every decision must be traceable in your commits. Follow these three rules:

1. **Give each decision an ID**: `D1`, `D2`, `D3`, and so on, in the order you make them.
2. **Log it when you make it.** Add the entry to this file in the same commit as the first code that carries the decision out, or in an earlier commit. Don't write the log at the end.
3. **Tag every commit that carries the decision out** with a trailer on the last line of the commit message:

   ```
   Add retry wrapper for outbound HTTP calls

   Decision: D4
   ```

   A commit that carries out more than one decision gets one trailer line per decision.

Don't squash, rebase or force-push your history, because that removes the link between this log and your code.

Check your links before you submit:

```
git log --grep="Decision: D4" --oneline
git log --oneline -- .worklog/README.md
```

The first command should list the commits for that decision. The second should show this file growing over the five days, not appearing in one commit at the end.

## About your build

| | |
|---|---|
| Stack you built in | |
| Interface (API, CLI, UI, other) | |
| Coding agent(s) and model(s) | |
| LLM used in the agent feature | |
| Extensions built, if any | |

## Decisions

Copy the block below once per decision.

### D1. Title of the decision

- **When:** day 1, 2, 3, 4 or 5
- **Area:** for example architecture, data, testing, tooling, interface, agent setup
- **Context:** what problem or question you faced
- **Options considered:** the alternatives you weighed, at least two
- **Choice:** what you went with
- **Why:** the reasons, including trade-offs you accepted
- **Agent's role:** what you asked your coding agent to do here, and where you steered, corrected or overruled it
- **Commits:** short hashes of the commits tagged `Decision: D1`, filled in as you go
- **Looking back:** would you decide the same way? What would you change with more time?

---

### Example

*Delete this example before you submit.*

### D1. Use one shared formatter config instead of editor defaults

- **When:** day 1
- **Area:** tooling
- **Context:** files written by the agent and by me were formatted differently, which made diffs noisy.
- **Options considered:** rely on editor defaults; add a formatter with a config file in the repo.
- **Choice:** a formatter with a config file, run before every commit.
- **Why:** clean diffs make the agent's changes easier to review. Trade-off: one extra setup step.
- **Agent's role:** I asked the agent to add the config and reformat the repo, then checked that only whitespace changed.
- **Commits:** `a1b2c3d`, `e4f5a6b`
- **Looking back:** same choice. I'd set it up before the first commit next time.

## Anything else

Optional: known limitations, shortcuts you took because of the five-day window, or what you'd build next.


### D1. Focus on bare minimum, then implement more features on top if there is a time

- **When:** day 1
- **Area:** specification
- **Context:** learning materials and advanced skills mapping were considered as a must
- **Options considered:** Map skills based on Stack overflow survey result, use learning materials from MDN
- **Choice:** hand-written role to skill and stack to skill mapper, everything else is optional
- **Why:** working with 3rd party data will add additional complexity, assuming time constraint having a working solution with bare minimum is better
- **Agent's role:** I asked agent to go over the spec and answer opened questions. He provided several options which later became optional instead of a must.
- **Commits:** 
- **Looking back:** same choice

### D2. Java stack with PostgreSQL and JWT

- **When:** day 1
- **Area:** architecture
- **Context:** Java was fixed, the rest of the stack was open. The database and the session mechanism needed weighing.
- **Options considered:** SQLite or PostgreSQL; server-side sessions or JWT; Anthropic Java SDK, Spring AI or LangChain4j; React or Thymeleaf with htmx.
- **Choice:** PostgreSQL, JWT in a cookie, Anthropic Java SDK, React
- **Why:** PostgreSQL allows more than one app server and has strict column and date types. JWT is enough because a 6-month session is not a must. React suits a profile draft that lives only on the client.
- **Agent's role:** I asked the agent for stack options with justification. It first proposed server-side sessions, I overruled that with JWT.
- **Commits:** 
- **Looking back:**

### D3. Package by feature project structure

- **When:** day 1
- **Area:** architecture
- **Context:** Once features and stack were pinned, structure of the project had to be decided
- **Options considered:** By layer, by feature, hexagonal, Maven multi-module
- **Choice:** By feature
- **Why:** Project scope is very small, any other structure would add cognitive complexity to the solution with almost no benefit
- **Agent's role:** I asked the agent to suggest multiple structure types for the set of features and chosen stack
- **Commits:** 
- **Looking back:**

### D4. Plain Git hook with Betterleaks against committed secrets

- **When:** day 1
- **Area:** tooling
- **Context:** .env files, key files and secrets in code must not reach the repository
- **Options considered:** husky or a plain Git hook; hand-written patterns, Gitleaks or Betterleaks
- **Choice:** a plain Git hook in .githooks with Betterleaks
- **Why:** husky needs a package.json at the repo root only for this. Gitleaks gets security patches only, Betterleaks is its actively developed successor
- **Agent's role:** I asked for a husky hook and an alternative if husky was a poor fit. The agent suggested this setup and listed the test cases, I approved them before implementation.
- **Commits:** 
- **Looking back:**

### D5. Give up on Sign up screen, use plain script instead

- **When:** day 2
- **Area:** interface
- **Context:** the way account is created in the system for the first time
- **Options considered:** Sign up page with future possibility to send emails
- **Choice:** just plain script
- **Why:** after agent had implemented the feature it turned out that Sign up screen is redundant, since plain login script can create accounts as well
- **Agent's role:** I asked agent to implement first issue, after which he started to dig into very specific cases about sign in, which took a lot of time and context
- **Commits:** 
- **Looking back:**

### D6. Consider multiple features optional

- **When:** day 2
- **Area:** specification
- **Context:** many features outside 5 core mentioned in starter kit were considered as a must
- **Options considered:** web search for learning materials, actions change log, account email sign in
- **Choice:** focus only on core features like: pick skills, pick goal, change goal progress in Learning
- **Why:** it's simply not enough time to go through all of these features
- **Agent's role:** I asked agent to plan issue based on the spec. Once he presented me all the issues I realized that many of them has to become optional
- **Commits:** 
- **Looking back:**

### D7. Give up on test cases writer agent

- **When:** day 2
- **Area:** tooling
- **Context:** set of agents that work on the implementation and testing
- **Options considered:** implement features with or without dedicated test spec writer agent
- **Choice:** delete the agent
- **Why:** first run with this agent produced very excessive test cases, whereas the core functionality is already mentioned in the issues, so I decided to use Definition of Done from the issues directly to save time and tokens
- **Agent's role:** None - agent just showed inefficiency of the approach I came up with initially
- **Commits:** 
- **Looking back:**

### D8. Make catalog shared in the spec

- **When:** day 2
- **Area:** specification
- **Context:** dependency graph with allowed imports
- **Options considered:** keep initial idea (catalog is only reachable via profile or goal) or make catalog used by any other module
- **Choice:** update spec and make catalog available
- **Why:** catalog serves role and stack mappings which is very common utility and will likely be used by any module. No harm in making it available everywhere
- **Agent's role:** After code review agent has spotted this inconsistency and suggested the move. I agreed after few clarification questions
- **Commits:** 
- **Looking back:**

### D9. Store the onboarding chat on the server

- **When:** day 2
- **Area:** architecture
- **Context:** the onboarding agent is multi-turn. The initial issue had the client keep the whole conversation and PDFs and re-send them every turn.
- **Options considered:** client keeps and re-sends everything; server stores the conversation and the PDF in the database
- **Choice:** server stores the chat and the attachment; the editable draft still lives only on the client
- **Why:** smaller requests, the user can't forge past agent replies, a reload keeps the chat, and the server can count turns for limits. Trade-off: two new tables.
- **Agent's role:** I questioned the client-only design from the issue; the agent agreed, proposed storing the PDF in the database and listed what changes in the issue. I decided to keep chats after onboarding instead of deleting them.
- **Commits:**
- **Looking back:**

### D10. Protect the LLM budget with limits

- **When:** day 2
- **Area:** agent setup
- **Context:** anyone with a session cookie could call the agent endpoint and run up LLM costs, or blow up the context with large inputs
- **Options considered:** per-user daily limit, global daily cap, one turn at a time, input caps (files, pages, text), reply length cap, tool call cap
- **Choice:** one turn at a time per user, 10 messages and one chat per account, a global daily cap, one PDF up to 10 MB and 20 pages, capped catalog lookups per turn
- **Why:** accounts are cheap to create, so per-user limits alone don't protect the budget. One chat per account already makes a per-user daily limit redundant.
- **Agent's role:** I raised the risk; the agent proposed the limits. I dropped the reply length cap as over the top, and reduced attachments from 3 PDFs to 1.
- **Commits:**
- **Looking back:**
