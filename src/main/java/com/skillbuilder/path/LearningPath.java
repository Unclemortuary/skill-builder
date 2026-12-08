package com.skillbuilder.path;

import java.util.List;

/**
 * The goal compared with the profile. It is computed on every request and never stored.
 *
 * @param complete true when every step is learned
 */
public record LearningPath(boolean complete, List<Group> groups) {

    /** In the order that settles a tie between groups. */
    public enum Type {
        ROLE, STACK, SKILL
    }

    /** @param id the type with the role id, stack id or skill id, such as "role:android-developer" */
    public record Group(String id, Type type, String name, List<Step> steps) {
    }

    /** @param mandatoryFor the skills of the goal that this one must be learned for, by ascending id */
    public record Step(int skillId, String name, Integer parentId, boolean learned, List<Integer> mandatoryFor) {
    }
}
