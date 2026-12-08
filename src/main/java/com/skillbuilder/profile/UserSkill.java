package com.skillbuilder.profile;

import org.springframework.data.relational.core.mapping.Table;

/** A skill in one user's profile. */
@Table("user_skills")
record UserSkill(int skillId, Level level, int years, Source source) {

    enum Level {
        BASIC, INTERMEDIATE, ADVANCED, EXPERT
    }

    /** PROFILE: entered or last edited on the profile. LEARNING: ticked on the learning path. */
    enum Source {
        PROFILE, LEARNING
    }
}
