# Skill profile collection

As a user of the platform I want to be able to submit my current skill levels. Once submitted I can see them shown on the platform.

Proposed solution:
- On the first login, there is an onboarding flow presented as a chat window with just a textarea input
- Skills are taken from the predefined skills map (skills.json)
- LLM Agent with set of tools is used to get information from the user.
- Agent can:
    - Parse attached PDF or docx document
    - Parse user's input and fill in skills
- Once the information is gathered and saved it is presented as a skills list on the My skills page. User can edit and correct the skills.

Edge cases:
- If LLM is not available user is prompted to enter skills by hand
- Skill profile can be changed later when goal and gap analysis are ready - there should be warning that current goal will be affected (in case user deleted a skill that is marked as already learned)