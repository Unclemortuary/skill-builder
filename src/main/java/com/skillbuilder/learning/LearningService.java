package com.skillbuilder.learning;

import java.util.Optional;
import java.util.UUID;

import com.skillbuilder.path.LearningPath;
import com.skillbuilder.path.PathService;
import com.skillbuilder.profile.ProfileService;
import org.springframework.stereotype.Service;

/**
 * Ticking and unticking the steps of the path.
 *
 * <p>No transaction spans a whole method: the path service reads the goal and the profile in one of
 * its own, which it can only do when it is not already inside another.
 */
@Service
class LearningService {

    /** @param groupId the id of the group that has the step */
    record NextStep(int skillId, String name, String groupId) {
    }

    /** @param nextStep the first unlearned step in path order, or null when the path is complete */
    record Progress(LearningPath path, NextStep nextStep) {
    }

    /** A tick or untick that was not made. The message is for the user. */
    static class RefusedException extends RuntimeException {

        private RefusedException(String message) {
            super(message);
        }
    }

    private final PathService paths;
    private final ProfileService profile;

    LearningService(PathService paths, ProfileService profile) {
        this.paths = paths;
        this.profile = profile;
    }

    /** Empty if the user has no goal. */
    Optional<Progress> tick(UUID accountId, int skillId) {
        return paths.find(accountId).map(path -> {
            requireStep(path, skillId);
            profile.addLearned(accountId, skillId);
            return progress(accountId);
        });
    }

    /** Empty if the user has no goal. */
    Optional<Progress> untick(UUID accountId, int skillId) {
        return paths.find(accountId).map(path -> {
            requireStep(path, skillId);
            if (!profile.removeLearned(accountId, skillId)) {
                throw new RefusedException("Remove this skill in your skills profile.");
            }
            return progress(accountId);
        });
    }

    private static void requireStep(LearningPath path, int skillId) {
        boolean isStep = path.groups()
                .stream()
                .flatMap(group -> group.steps().stream())
                .anyMatch(step -> step.skillId() == skillId);
        if (!isStep) {
            throw new RefusedException("This skill is not in your learning path.");
        }
    }

    /** Read again, so that it shows the change. */
    private Progress progress(UUID accountId) {
        LearningPath path = paths.find(accountId).orElseThrow();
        NextStep next = path.groups()
                .stream()
                .flatMap(group -> group.steps()
                        .stream()
                        .filter(step -> !step.learned())
                        .map(step -> new NextStep(step.skillId(), step.name(), group.id())))
                .findFirst()
                .orElse(null);
        return new Progress(path, next);
    }
}
