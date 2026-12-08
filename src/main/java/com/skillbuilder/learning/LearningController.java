package com.skillbuilder.learning;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** The signed-in user's learned steps. SecurityConfig requires a session for every /api path. */
@RestController
class LearningController {

    /** Only a number matches, so anything else in this place is a 404. */
    private static final String LEARNED_PATH = "/api/learning/steps/{skillId:\\d+}/learned";

    private final LearningService learning;

    LearningController(LearningService learning) {
        this.learning = learning;
    }

    @PutMapping(LEARNED_PATH)
    LearningService.Progress tick(@AuthenticationPrincipal Jwt jwt, @PathVariable int skillId) {
        return learning.tick(accountId(jwt), skillId).orElseThrow(LearningController::noGoal);
    }

    @DeleteMapping(LEARNED_PATH)
    LearningService.Progress untick(@AuthenticationPrincipal Jwt jwt, @PathVariable int skillId) {
        return learning.untick(accountId(jwt), skillId).orElseThrow(LearningController::noGoal);
    }

    @ExceptionHandler
    ErrorResponse refused(LearningService.RefusedException refused) {
        return ErrorResponse.create(refused, HttpStatus.CONFLICT, refused.getMessage());
    }

    private static UUID accountId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    private static ResponseStatusException noGoal() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "There is no goal yet.");
    }
}
