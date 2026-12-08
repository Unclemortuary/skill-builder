package com.skillbuilder.goal;

import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.skillbuilder.catalog.RoleStackMatcher;
import com.skillbuilder.catalog.Skill;
import com.skillbuilder.catalog.SkillCatalog;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** A user's goal, and what a goal made of the user's picks needs. Expects ids that exist. */
@Service
public class GoalService {

    /** A chosen role or stack. */
    public record Choice(String id, String name) {
    }

    /** @param mandatoryFor the other skills of the goal that this one must be learned for, by ascending id */
    public record GoalSkill(int skillId, String name, Integer parentId, List<Integer> mandatoryFor) {
    }

    record Preview(List<Choice> roles, List<Choice> stacks, List<GoalSkill> skills) {
    }

    /** A goal as the user wants it saved. */
    record Draft(String summary, Set<String> roleIds, Set<String> stackIds, Set<Integer> skillIds) {
    }

    public record SavedGoal(String summary, List<Choice> roles, List<Choice> stacks, List<GoalSkill> skills,
            Instant createdAt, Instant updatedAt) {
    }

    /** @param requiredBy the skills of the list that need the missing one, by ascending id */
    record MissingParent(int skillId, List<Integer> requiredBy) {
    }

    /**
     * What a draft breaks of the rules of goals.
     *
     * @param rolesWithoutSkills the chosen roles that have none of their own skills in the list
     * @param stacksWithoutSkills the chosen stacks that have none of their own skills in the list
     * @param missingParents the ancestors that the skills need and the list lacks: top-level skills
     *                       first, then by name
     */
    record Violations(boolean noSkills, List<String> rolesWithoutSkills, List<String> stacksWithoutSkills,
            List<MissingParent> missingParents) {

        boolean any() {
            return noSkills || !rolesWithoutSkills.isEmpty() || !stacksWithoutSkills.isEmpty()
                    || !missingParents.isEmpty();
        }
    }

    /** A draft that was not saved because it breaks the rules. */
    static class InvalidGoalException extends RuntimeException {

        final Violations violations;

        private InvalidGoalException(Violations violations) {
            super("The goal breaks the rules: " + violations);
            this.violations = violations;
        }
    }

    private final GoalRepository goals;
    private final SkillCatalog catalog;
    private final RoleStackMatcher rolesAndStacks;

    GoalService(GoalRepository goals, SkillCatalog catalog, RoleStackMatcher rolesAndStacks) {
        this.goals = goals;
        this.catalog = catalog;
        this.rolesAndStacks = rolesAndStacks;
    }

    /** Saves nothing. */
    Preview preview(Set<String> roleIds, Set<String> stackIds, Set<Integer> skillIds) {
        List<RoleStackMatcher.Entry> roles = chosen(rolesAndStacks.roles(), roleIds);
        List<RoleStackMatcher.Entry> stacks = chosen(rolesAndStacks.stacks(), stackIds);
        Stream<Integer> mapped = Stream.concat(roles.stream(), stacks.stream())
                .flatMap(entry -> entry.skillIds().stream());
        return new Preview(
                choices(roles),
                choices(stacks),
                describe(withParents(Stream.concat(mapped, skillIds.stream()).toList())));
    }

    /** The rules that creating or replacing a goal with this draft would refuse it for. */
    Violations violations(Draft draft) {
        Set<Integer> skillIds = draft.skillIds();
        return new Violations(
                skillIds.isEmpty(),
                withoutSkills(chosen(rolesAndStacks.roles(), draft.roleIds()), skillIds),
                withoutSkills(chosen(rolesAndStacks.stacks(), draft.stackIds()), skillIds),
                missingParents(skillIds));
    }

    /** Empty if the user has no goal. All parts are read from the same moment, even during a change. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<SavedGoal> find(UUID accountId) {
        return read(accountId);
    }

    /** Empty if the user has a goal already. */
    @Transactional
    Optional<SavedGoal> create(UUID accountId, Draft draft) {
        check(draft);
        if (!goals.insert(accountId, draft.summary())) {
            return Optional.empty();
        }
        addParts(accountId, draft);
        return read(accountId);
    }

    /** Empty if the user has no goal. */
    @Transactional
    Optional<SavedGoal> replace(UUID accountId, Draft draft) {
        check(draft);
        // Comes first: it makes changes of one goal take turns, so their parts are never mixed
        if (!goals.update(accountId, draft.summary())) {
            return Optional.empty();
        }
        goals.removeRoles(accountId);
        goals.removeStacks(accountId);
        goals.removeSkills(accountId);
        addParts(accountId, draft);
        return read(accountId);
    }

    private void check(Draft draft) {
        Violations violations = violations(draft);
        if (violations.any()) {
            throw new InvalidGoalException(violations);
        }
    }

    private List<MissingParent> missingParents(Set<Integer> skillIds) {
        return describe(withParents(skillIds))
                .stream()
                .filter(skill -> !skillIds.contains(skill.skillId()))
                .map(skill -> new MissingParent(skill.skillId(),
                        skill.mandatoryFor().stream().filter(skillIds::contains).toList()))
                .toList();
    }

    private void addParts(UUID accountId, Draft draft) {
        draft.roleIds().forEach(roleId -> goals.addRole(accountId, roleId));
        draft.stackIds().forEach(stackId -> goals.addStack(accountId, stackId));
        draft.skillIds().forEach(skillId -> goals.addSkill(accountId, skillId));
    }

    private Optional<SavedGoal> read(UUID accountId) {
        return goals.find(accountId)
                .map(goal -> new SavedGoal(
                        goal.summary(),
                        choices(chosen(rolesAndStacks.roles(), Set.copyOf(goals.roleIds(accountId)))),
                        choices(chosen(rolesAndStacks.stacks(), Set.copyOf(goals.stackIds(accountId)))),
                        describe(withParents(goals.skillIds(accountId))),
                        goal.createdAt(),
                        goal.updatedAt()));
    }

    /** Sorted by name, as the full lists are. */
    private static List<RoleStackMatcher.Entry> chosen(List<RoleStackMatcher.Entry> all, Set<String> ids) {
        return all.stream().filter(entry -> ids.contains(entry.id())).toList();
    }

    private static List<Choice> choices(List<RoleStackMatcher.Entry> entries) {
        return entries.stream().map(entry -> new Choice(entry.id(), entry.name())).toList();
    }

    private static List<String> withoutSkills(List<RoleStackMatcher.Entry> entries, Set<Integer> skillIds) {
        return entries.stream()
                .filter(entry -> entry.skillIds().stream().noneMatch(skillIds::contains))
                .map(RoleStackMatcher.Entry::id)
                .toList();
    }

    /** These skills and all their ancestors, each once. */
    private Set<Integer> withParents(Collection<Integer> skillIds) {
        return skillIds.stream()
                .flatMap(id -> Stream.concat(Stream.of(id),
                        catalog.ancestors(id).orElseThrow().stream().map(Skill::id)))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** Each of these skills with those of them that need it: top-level skills first, then by name. */
    private List<GoalSkill> describe(Collection<Integer> skillIds) {
        Map<Skill, List<Skill>> ancestors = skillIds.stream()
                .map(id -> catalog.find(id).orElseThrow())
                .collect(Collectors.toMap(Function.identity(), skill -> catalog.ancestors(skill.id()).orElseThrow()));
        Comparator<Skill> order = Comparator.<Skill>comparingInt(skill -> ancestors.get(skill).size())
                .thenComparing(Skill::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparingInt(Skill::id);
        return ancestors.keySet()
                .stream()
                .sorted(order)
                .map(skill -> new GoalSkill(skill.id(), skill.name(), skill.parentId(), needing(skill, ancestors)))
                .toList();
    }

    private static List<Integer> needing(Skill skill, Map<Skill, List<Skill>> ancestors) {
        return ancestors.entrySet()
                .stream()
                .filter(other -> other.getValue().contains(skill))
                .map(other -> other.getKey().id())
                .sorted()
                .toList();
    }
}
