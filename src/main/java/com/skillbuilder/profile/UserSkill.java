package com.skillbuilder.profile;

import java.util.Arrays;
import java.util.Optional;

import org.springframework.data.relational.core.mapping.Table;

/** A skill in one user's profile. */
@Table("user_skills")
record UserSkill(int skillId, Level level, int years, Source source) {

    static final int MAX_YEARS = 50;

    /** Years are a whole number from 0 to MAX_YEARS. */
    static boolean validYears(int years) {
        return years >= 0 && years <= MAX_YEARS;
    }

    enum Level {
        BASIC, INTERMEDIATE, ADVANCED, EXPERT;

        /** The level with exactly this name, or empty. */
        static Optional<Level> parse(String name) {
            return Arrays.stream(values()).filter(level -> level.name().equals(name)).findFirst();
        }
    }

    /** PROFILE: entered or last edited on the profile. LEARNING: ticked on the learning path. */
    enum Source {
        PROFILE, LEARNING
    }
}
