# Analyze skills gaps

Prerequisite: skills profile, goal

As a user I want to see the gaps between my goal and my current skills. These gaps become my set of learning set of skills. Once system analysis and suggestion is ready I can remove or add some skills.

Solution:
- The feature is available on the Goal page after skills profile and goal are saved
- The path is saved as a sequence of steps where each step is an individual skill.
- If the end goal includes a leaf skill (for ex. Nest.js) the path includes all the parent (for ex. Node.js is mandatory and it's parent Javascript is mandatory as well) presented as a skill group
- Skills to be learned should have an indication (a grey dot). Skills that are already learned should have an indication (green dot)
- If the end goal includes a role or a stack - the set of skills should be shown for that role/stack presented as a group. If some skills are present in skills profile, they are marked as done
- Skills does not have specific order, however, if skills group has the majority of skills completed it should be shown at the beginning since it's easier to complete the whole group. Also top level skills should be shown first (like Javascript), not after it's child skills
- Gap analysis should happen on the fly, so when the skill profile is changed there is no need to run async jobs to recalculate the new path

Open questions:
- How to analyze which skills are missing for the role/stack/project? 
- How role skills map to the skills from the skills graph?
- How stack skills map to the skills from the skills graph?
- How path should consider experience of a skill?

Edge cases: