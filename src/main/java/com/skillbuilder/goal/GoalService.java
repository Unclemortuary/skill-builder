package com.skillbuilder.goal;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import com.skillbuilder.catalog.RoleStackMatcher;
import com.skillbuilder.catalog.Skill;
import com.skillbuilder.catalog.SkillCatalog;
import org.springframework.stereotype.Service;

/** What a goal made of the user's picks needs. It comes from the catalog alone. */
@Service
class GoalService {

    /** A chosen role or stack. */
    record Choice(String id, String name) {
    }

    /** @param mandatoryFor the other skills of the goal that this one must be learned for, by ascending id */
    record GoalSkill(int skillId, String name, Integer parentId, List<Integer> mandatoryFor) {
    }

    record Preview(List<Choice> roles, List<Choice> stacks, List<GoalSkill> skills) {
    }

    private final SkillCatalog catalog;
    private final RoleStackMatcher rolesAndStacks;

    GoalService(SkillCatalog catalog, RoleStackMatcher rolesAndStacks) {
        this.catalog = catalog;
        this.rolesAndStacks = rolesAndStacks;
    }

    /** Expects ids that exist. Saves nothing. */
    Preview preview(Set<String> roleIds, Set<String> stackIds, Set<Integer> skillIds) {
        // Both lists come sorted by name, and filtering keeps that order
        List<RoleStackMatcher.Entry> roles = chosen(rolesAndStacks.roles(), roleIds);
        List<RoleStackMatcher.Entry> stacks = chosen(rolesAndStacks.stacks(), stackIds);
        Stream<Integer> mapped = Stream.concat(roles.stream(), stacks.stream())
                .flatMap(entry -> entry.skillIds().stream());
        return new Preview(
                choices(roles),
                choices(stacks),
                withParents(Stream.concat(mapped, skillIds.stream()).toList()));
    }

    private static List<RoleStackMatcher.Entry> chosen(List<RoleStackMatcher.Entry> all, Set<String> ids) {
        return all.stream().filter(entry -> ids.contains(entry.id())).toList();
    }

    private static List<Choice> choices(List<RoleStackMatcher.Entry> entries) {
        return entries.stream().map(entry -> new Choice(entry.id(), entry.name())).toList();
    }

    /** These skills and all their ancestors, each once: top-level skills first, then by name. */
    private List<GoalSkill> withParents(List<Integer> skillIds) {
        Map<Skill, List<Skill>> ancestors = new HashMap<>();
        for (int id : skillIds) {
            Skill skill = catalog.find(id).orElseThrow();
            Stream.concat(Stream.of(skill), catalog.ancestors(id).orElseThrow().stream())
                    .forEach(needed -> ancestors.put(needed, catalog.ancestors(needed.id()).orElseThrow()));
        }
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
