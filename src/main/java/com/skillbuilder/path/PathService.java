package com.skillbuilder.path;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.skillbuilder.catalog.RoleStackMatcher;
import com.skillbuilder.catalog.Skill;
import com.skillbuilder.goal.GoalService;
import com.skillbuilder.profile.ProfileService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** A user's learning path, from the goal and the profile as they are now. */
@Service
public class PathService {

    private final GoalService goals;
    private final ProfileService profile;
    private final RoleStackMatcher rolesAndStacks;

    PathService(GoalService goals, ProfileService profile, RoleStackMatcher rolesAndStacks) {
        this.goals = goals;
        this.profile = profile;
        this.rolesAndStacks = rolesAndStacks;
    }

    /** Empty if the user has no goal. The goal and the profile are read from the same moment. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<LearningPath> find(UUID accountId) {
        return goals.find(accountId).map(goal -> PathCalculator.calculate(
                mapped(rolesAndStacks.roles(), goal.roles()),
                mapped(rolesAndStacks.stacks(), goal.stacks()),
                goal.skills().stream()
                        .map(skill -> new Skill(skill.skillId(), skill.name(), skill.parentId()))
                        .toList(),
                profile.skillIds(accountId),
                profile.skillIdsAddedInProfile(accountId)));
    }

    /** The chosen roles or stacks with the skills mapped to them. */
    private static List<RoleStackMatcher.Entry> mapped(List<RoleStackMatcher.Entry> all,
            List<GoalService.Choice> chosen) {
        List<String> ids = chosen.stream().map(GoalService.Choice::id).toList();
        return all.stream().filter(entry -> ids.contains(entry.id())).toList();
    }
}
