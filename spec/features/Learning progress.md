# Learning progress

Prerequisite: gap analysis and path

As a user I want to track my progress on the way to the goal. I also want to see criteria which indicates when goal is completed. An intermediate step in the path should have learning materials or ideas on how to practice it. When I marked skill as completed - it is also reflected on my skill profile

Solution:
- The progress is tracked on the Learning page
- The same path sequence from gap analysis is shown here, but with ability to expand individual skill and see the criteria and materials.
- It is possible to unmark the skill as learned if it was marked by mistake. It should not be possible to unmark skills from skills profile
- Optional: Every skill completion is saved in a log. The log is shown underneath the graph. The log is never modified. The log is never used in calculation - it is just a history of actions. If path is active, any modifications to skill profile (i.e. add/remove a skill) are reflected in the log.
- When a skill from the group of skills are marked as complete - the first unfinished step in path order is suggested
- User ticks when a step is done, no extra questions or validations
- Optional: Live web search is performed via LLM for the set of skills. Recommendations (courses, books, articles) are capped to max 10 items and saved to the database as a long lived cache. If there are no materials - suggestions are empty. 
- A ticked skill saves to skills profile with Basic level and 0 years of experience

Edge cases:
- If user decides to change the goal midway, there should be a warning that current learning path will be changed. Skills that were learned and are still needed for the new goal can be mentioned in the warning to motivate the user
- When skill is unmarked, the log entry shows unmark, record is not deleted