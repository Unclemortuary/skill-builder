package com.skillbuilder.path;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.skillbuilder.catalog.RoleStackMatcher.Entry;
import com.skillbuilder.catalog.Skill;

/**
 * Splits the skills of a goal into ordered groups: one per role and stack, and one per line of skills
 * that no role or stack covers. Each skill is shown once, in the first group that has it.
 *
 * <p>The order of the groups counts only the skills added in the skills profile, so that ticking and
 * unticking steps moves nothing.
 */
final class PathCalculator {

    /** A group before the skills shown by earlier groups are taken out of it. */
    private record Candidate(String id, LearningPath.Type type, String name, Set<Skill> members, long inProfile) {

        long notInProfile() {
            return members.size() - inProfile;
        }
    }

    /** The higher share of members in the profile first, compared without rounding: a/b > c/d if a*d > c*b. */
    private static final Comparator<Candidate> HIGHER_SHARE_IN_PROFILE = (one, other) ->
            Long.compare(other.inProfile() * one.members().size(), one.inProfile() * other.members().size());

    private static final Comparator<Candidate> GROUP_ORDER = HIGHER_SHARE_IN_PROFILE
            .thenComparingLong(Candidate::notInProfile)
            .thenComparing(Candidate::type)
            .thenComparing(Candidate::name, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(Candidate::id);

    /** Every skill of the goal with its ancestors, nearest first. */
    private final Map<Skill, List<Skill>> ancestors;
    private final Set<Integer> learned;
    private final Set<Integer> addedInProfile;

    private PathCalculator(Collection<Skill> goalSkills, Set<Integer> learned, Set<Integer> addedInProfile) {
        Map<Integer, Skill> byId = goalSkills.stream().collect(Collectors.toMap(Skill::id, Function.identity()));
        this.ancestors = goalSkills.stream()
                .collect(Collectors.toMap(Function.identity(), skill -> ancestorsOf(skill, byId)));
        this.learned = learned;
        this.addedInProfile = addedInProfile;
    }

    /**
     * @param roles the roles of the goal, each with all the skills mapped to it
     * @param stacks the stacks of the goal, in the same form
     * @param goalSkills the skills of the goal, with every ancestor of each
     * @param learned the ids of all skills in the profile, ticked ones included
     * @param addedInProfile the ids of those added in the skills profile
     */
    static LearningPath calculate(List<Entry> roles, List<Entry> stacks, Collection<Skill> goalSkills,
            Set<Integer> learned, Set<Integer> addedInProfile) {
        return new PathCalculator(goalSkills, learned, addedInProfile).calculate(roles, stacks);
    }

    private static List<Skill> ancestorsOf(Skill skill, Map<Integer, Skill> byId) {
        List<Skill> line = new ArrayList<>();
        for (Integer id = skill.parentId(); id != null; id = line.getLast().parentId()) {
            line.add(byId.get(id));
        }
        return line;
    }

    private LearningPath calculate(List<Entry> roles, List<Entry> stacks) {
        List<Candidate> candidates = new ArrayList<>();
        roles.forEach(role -> candidates.add(candidate(LearningPath.Type.ROLE, role)));
        stacks.forEach(stack -> candidates.add(candidate(LearningPath.Type.STACK, stack)));
        candidates.addAll(skillCandidates(candidates));
        // A role or stack can have none of its skills in the goal, and then it has no share to compare
        candidates.removeIf(candidate -> candidate.members().isEmpty());
        candidates.sort(GROUP_ORDER);

        Set<Skill> shown = new HashSet<>();
        List<LearningPath.Group> groups = new ArrayList<>();
        for (Candidate candidate : candidates) {
            List<LearningPath.Step> steps = steps(candidate.members().stream().filter(shown::add).toList());
            if (!steps.isEmpty()) {
                groups.add(new LearningPath.Group(candidate.id(), candidate.type(), candidate.name(), steps));
            }
        }
        boolean complete = ancestors.keySet().stream().allMatch(this::isLearned);
        return new LearningPath(complete, groups);
    }

    private Candidate candidate(LearningPath.Type type, Entry entry) {
        Stream<Skill> mapped = ancestors.keySet().stream().filter(skill -> entry.skillIds().contains(skill.id()));
        return candidate(type.name().toLowerCase(Locale.ROOT) + ":" + entry.id(), type, entry.name(), mapped);
    }

    /**
     * Groups for the skills that no role or stack has. A group is named after a skill that none of the
     * others needs, so a skill and its parent end up in one group.
     */
    private List<Candidate> skillCandidates(List<Candidate> rolesAndStacks) {
        Set<Skill> covered = rolesAndStacks.stream()
                .flatMap(candidate -> candidate.members().stream())
                .collect(Collectors.toSet());
        List<Skill> remaining = ancestors.keySet().stream().filter(skill -> !covered.contains(skill)).toList();
        return remaining.stream()
                .filter(skill -> remaining.stream().noneMatch(other -> ancestors.get(other).contains(skill)))
                .map(skill -> candidate("skill:" + skill.id(), LearningPath.Type.SKILL, skill.name(),
                        Stream.of(skill)))
                .toList();
    }

    /** A group of these skills and all their ancestors. */
    private Candidate candidate(String id, LearningPath.Type type, String name, Stream<Skill> skills) {
        Set<Skill> members = skills
                .flatMap(skill -> Stream.concat(Stream.of(skill), ancestors.get(skill).stream()))
                .collect(Collectors.toSet());
        long inProfile = members.stream().filter(skill -> addedInProfile.contains(skill.id())).count();
        return new Candidate(id, type, name, members, inProfile);
    }

    /** Top-level skills first, then by name, so a parent always comes before its children. */
    private List<LearningPath.Step> steps(List<Skill> skills) {
        return skills.stream()
                .sorted(Comparator.<Skill>comparingInt(skill -> ancestors.get(skill).size())
                        .thenComparing(Skill::name, String.CASE_INSENSITIVE_ORDER)
                        .thenComparingInt(Skill::id))
                .map(skill -> new LearningPath.Step(
                        skill.id(), skill.name(), skill.parentId(), isLearned(skill), neededFor(skill)))
                .toList();
    }

    private List<Integer> neededFor(Skill skill) {
        return ancestors.entrySet()
                .stream()
                .filter(other -> other.getValue().contains(skill))
                .map(other -> other.getKey().id())
                .sorted()
                .toList();
    }

    private boolean isLearned(Skill skill) {
        return learned.contains(skill.id());
    }
}
