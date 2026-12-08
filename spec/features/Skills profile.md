# Skill profile collection

As a user of the platform I want to be able to submit my current skill levels. Once submitted I can see them shown on the platform.

Proposed solution:
- On the first login, there is an onboarding flow presented and user can 
- Skills are taken from the skills database, filled from skills.json
- Each skill must have
    - Level (Basic, Intermediate, Advanced, Expert)
    - Years of experience, 0 to 50
- LLM Agent with set of tools is used to get information from the user.
- Agent can:
    - Parse attached PDFs
    - Parse user's input and fill in skills
    - Agent can ask follow-up questions (multi-turn)
    - Agent is available only during onboarding (when profile is empty)
- Once the information is gathered and saved it is presented as a skills list on the My skills page. User can edit and correct the skills.
- Before the skill profile is saved there is a draft entity that exists only on the client
- Before profile is saved the draft is presented to the user to confirm/modify

Edge cases:
- If LLM is not available (timeout, rate limit) perform a limited retry, then user is prompted to enter skills by hand. User's text and attachment are never deleted
- If LLM fails midway - show profile draft for the user with what was selected already
- Skill profile can be changed later when goal and gap analysis are ready - there should be warning that current goal will be affected (in case user deleted a skill that is marked as already learned). The warning shows only when the removed skill is a learned step of the current path
- Adding a skill does not add its parent skills