# Set up a goal and form the plan to achieve it

As a user I want to set a goal (role, project or a new stack) for my learning. Once saved I want to see my goal and be able to correct it.

Solution:
- Role and stacks are taken from the role/stack picker with predefined roles and stacks. Roles and stacks are stored in database
- A goal can include:
    - a skill from the skills map
    - a role from the roles picker
    - a stack from the stack picker
- The feature is available on the Goal page
- LLM Agent with set of tools is used to setup the goal. The main flow is manual, LLM feature is optional
- Agent can:
    - Analyze user's input (can be project description, role name at a company or without it, stack name) and match it to the list of skills
    - Agent can map free text user's description of a project to skills.
- Goal is saved as the list of skills/roles/stacks + user's input summary (for ex. "I want to be able to build Android mobile apps"). The goal contains all needed skills for the role/stack/project, user can remove or add additional skills. Skill profile has nothing to do with the goal. Gap analysis happens later as a diff between skills profile and goal.
- 1 Goal per user. Created once, changed later

Edge cases:
- If LLM is not available user is prompted to pick the skills manually from skills picker