package com.skillbuilder.profile;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.skillbuilder.catalog.Skill;
import com.skillbuilder.catalog.SkillCatalog;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A user's skills. Expects skill ids that are in the catalog when adding. */
@Service
public class ProfileService {

    /** A profile skill together with its name and parent from the catalog. */
    record ProfileSkill(int skillId, String name, Integer parentId, UserSkill.Level level, int years,
            UserSkill.Source source) {
    }

    private final UserSkillRepository userSkills;
    private final SkillCatalog catalog;

    ProfileService(UserSkillRepository userSkills, SkillCatalog catalog) {
        this.userSkills = userSkills;
        this.catalog = catalog;
    }

    /** Sorted by name. */
    List<ProfileSkill> skills(UUID accountId) {
        return userSkills.findByAccountId(accountId)
                .stream()
                .map(this::withCatalogDetails)
                .sorted(Comparator.comparing(ProfileSkill::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /** The ids of the user's skills, whatever their level. */
    public Set<Integer> skillIds(UUID accountId) {
        return userSkills.findByAccountId(accountId)
                .stream()
                .map(UserSkill::skillId)
                .collect(Collectors.toSet());
    }

    /** The ids of the skills entered or edited on the profile, without those only ticked on the learning path. */
    public Set<Integer> skillIdsAddedInProfile(UUID accountId) {
        return userSkills.findByAccountId(accountId)
                .stream()
                .filter(skill -> skill.source() == UserSkill.Source.PROFILE)
                .map(UserSkill::skillId)
                .collect(Collectors.toSet());
    }

    /** Adds this skill only, not its parents. Empty if it is already in the profile. */
    @Transactional
    Optional<ProfileSkill> add(UUID accountId, UserSkill skill) {
        return userSkills.insert(accountId, skill.skillId(), skill.level(), skill.years(), skill.source())
                ? Optional.of(withCatalogDetails(skill))
                : Optional.empty();
    }

    /** Empty if the skill is not in the profile. */
    @Transactional
    Optional<ProfileSkill> update(UUID accountId, UserSkill skill) {
        return userSkills.update(accountId, skill.skillId(), skill.level(), skill.years(), skill.source())
                ? Optional.of(withCatalogDetails(skill))
                : Optional.empty();
    }

    /** False if the skill is not in the profile. */
    @Transactional
    boolean remove(UUID accountId, int skillId) {
        return userSkills.delete(accountId, skillId);
    }

    /**
     * Adds a skill ticked on the learning path, as basic and without years. A skill that is already in
     * the profile stays as it is.
     */
    @Transactional
    public void addLearned(UUID accountId, int skillId) {
        userSkills.insert(accountId, skillId, UserSkill.Level.BASIC, 0, UserSkill.Source.LEARNING);
    }

    /**
     * Removes a skill that came from a tick and was not edited since. False if the skill stays because
     * it was entered or edited on the profile. True otherwise, also if it was not in the profile.
     */
    @Transactional
    public boolean removeLearned(UUID accountId, int skillId) {
        userSkills.deleteLearned(accountId, skillId);
        return userSkills.findByAccountId(accountId)
                .stream()
                .noneMatch(skill -> skill.skillId() == skillId && skill.source() == UserSkill.Source.PROFILE);
    }

    private ProfileSkill withCatalogDetails(UserSkill userSkill) {
        Skill skill = catalog.find(userSkill.skillId()).orElseThrow();
        return new ProfileSkill(skill.id(), skill.name(), skill.parentId(), userSkill.level(), userSkill.years(),
                userSkill.source());
    }
}
