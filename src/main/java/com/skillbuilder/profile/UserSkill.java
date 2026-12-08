package com.skillbuilder.profile;

import org.springframework.data.relational.core.mapping.Table;

/** A skill in one user's profile. */
@Table("user_skills")
record UserSkill(int skillId, Level level, int years) {

    enum Level {
        BASIC, INTERMEDIATE, ADVANCED, EXPERT
    }
}
