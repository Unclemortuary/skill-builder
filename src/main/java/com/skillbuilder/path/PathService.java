package com.skillbuilder.path;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import com.skillbuilder.catalog.RoleStackMatcher;
import com.skillbuilder.catalog.Skill;
import com.skillbuilder.catalog.SkillCatalog;
import com.skillbuilder.goal.GoalService;
import com.skillbuilder.profile.ProfileService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** A user's learning path, from the goal and the profile as they are now. */
@Service
class PathService {

    private final GoalService goals;
    private final ProfileService profile;
    private final RoleStackMatcher rolesAndStacks;
    private final SkillCatalog catalog;

    PathService(GoalService goals, ProfileService profile, RoleStackMatcher rolesAndStacks, SkillCatalog catalog) {
        this.goals = goals;
        this.profile = profile;
        this.rolesAndStacks = rolesAndStacks;
        this.catalog = catalog;
    }

    /** Empty if the user has no goal. The goal and the profile are read from the same moment. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    Optional<LearningPath> find(UUID accountId) {
        return goals.find(accountId).map(goal -> PathCalculator.calculate(
                mapped(rolesAndStacks.roles(), goal.roles()),
                mapped(rolesAndStacks.stacks(), goal.stacks()),
                withAncestors(goal.skills()),
                profile.skillIds(accountId)));
    }

    /**
     * The skills of the goal and all their ancestors in the catalog, each once. A saved goal can lack an
     * ancestor if the catalog changed after it was saved.
     */
    private List<Skill> withAncestors(List<GoalService.GoalSkill> goalSkills) {
        return goalSkills.stream()
                .flatMap(goalSkill -> Stream.concat(
                        Stream.of(catalog.find(goalSkill.skillId()).orElseThrow()),
                        catalog.ancestors(goalSkill.skillId()).orElseThrow().stream()))
                .distinct()
                .toList();
    }

    /** The chosen roles or stacks with the skills mapped to them. */
    private static List<RoleStackMatcher.Entry> mapped(List<RoleStackMatcher.Entry> all,
            List<GoalService.Choice> chosen) {
        List<String> ids = chosen.stream().map(GoalService.Choice::id).toList();
        return all.stream().filter(entry -> ids.contains(entry.id())).toList();
    }
}
