# Analyze skills gaps

Prerequisite: skills profile, goal

As a user I want to see the gaps between my goal and my current skills. These gaps become my set of learning set of skills. Once system analysis and suggestion is ready I can remove or add some skills before the final goal is saved.

Solution:
- The feature is available on the Learning page after skills profile and goal are saved
- The path is presented as a sequence of steps where each step is an individual skill.
- The path and gaps are calculated on the fly based on the diff between skills profile and the goal. This way if user changes skills profile by hand - there is no need to update goal in the database
- A parent in skills.json is a mandatory prerequisite of its children. A skill in the goal brings all its parents into the path, shown as one group.
- Skills to be learned should have an indication (a grey dot). Skills that are already learned should have an indication (green dot). A skill in the profile counts as learned, regardless of it's level
- If the end goal includes a role or a stack - the set of skills should be shown for that role/stack presented as a group. If some skills are present in skills profile, they are marked as done
- Skills does not have specific order, however, if skills group has the majority of skills completed it should be shown at the beginning since it's easier to complete the whole group. Also top level skills should be shown first (like Javascript), not after it's child skills
- If goal contains a role (checked by a fuzzy text match) the skills are taken from a hand-written predefined role to skill map
- If goal contains a stack (checked by a fuzzy text match) the skills are taken from a hand-written predefined stack to skill map

Edge cases:
- Mandatory skill (a parent of a skill that is still in the goal) removals are not allowed
- It should not be possible to save empty goal