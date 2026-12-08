package com.skillbuilder.profile;

/** A skill the agent proposes for the profile. The id, name and parent are the catalog's. */
record DraftSkill(int skillId, String name, Integer parentId, UserSkill.Level level, int years) {
}
