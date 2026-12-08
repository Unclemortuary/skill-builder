package com.skillbuilder.profile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import com.skillbuilder.catalog.SkillCatalog;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

/**
 * The signed-in user's skills. SecurityConfig requires a session for every /api path.
 *
 * <p>Request bodies are checked field by field on the raw JSON: converting them to Java types first
 * would accept values such as 2.5 or "5" as years, and would report only the first wrong field.
 */
@RestController
class ProfileController {

    private static final int MAX_YEARS = 50;
    /** Only a number matches, so anything else in this place is a 404. */
    private static final String SKILL_PATH = "/api/profile/skills/{skillId:\\d+}";

    private final ProfileService profile;
    private final SkillCatalog catalog;

    ProfileController(ProfileService profile, SkillCatalog catalog) {
        this.profile = profile;
        this.catalog = catalog;
    }

    private record FieldError(String field, String message) {
    }

    @GetMapping("/api/profile/skills")
    List<ProfileService.ProfileSkill> skills(@AuthenticationPrincipal Jwt jwt) {
        return profile.skills(accountId(jwt));
    }

    @PostMapping("/api/profile/skills")
    @ResponseStatus(HttpStatus.CREATED)
    ProfileService.ProfileSkill add(@AuthenticationPrincipal Jwt jwt, @RequestBody JsonNode body) {
        List<FieldError> errors = new ArrayList<>();
        Integer skillId = catalogSkillId(body, errors);
        UserSkill.Level level = level(body, errors);
        Integer years = years(body, errors);
        rejectIfAny(errors);

        return profile.add(accountId(jwt), new UserSkill(skillId, level, years))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "The skill is already in the profile."));
    }

    @PutMapping(SKILL_PATH)
    ProfileService.ProfileSkill update(
            @AuthenticationPrincipal Jwt jwt, @PathVariable int skillId, @RequestBody JsonNode body) {
        List<FieldError> errors = new ArrayList<>();
        UserSkill.Level level = level(body, errors);
        Integer years = years(body, errors);
        rejectIfAny(errors);

        return profile.update(accountId(jwt), new UserSkill(skillId, level, years))
                .orElseThrow(ProfileController::notInProfile);
    }

    @DeleteMapping(SKILL_PATH)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@AuthenticationPrincipal Jwt jwt, @PathVariable int skillId) {
        if (!profile.remove(accountId(jwt), skillId)) {
            throw notInProfile();
        }
    }

    private static UUID accountId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    private static ResponseStatusException notInProfile() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "The skill is not in the profile.");
    }

    private Integer catalogSkillId(JsonNode body, List<FieldError> errors) {
        JsonNode value = body.path("skillId");
        if (isInt(value) && catalog.find(value.intValue()).isPresent()) {
            return value.intValue();
        }
        errors.add(new FieldError("skillId", "Must be the id of a skill in the catalog."));
        return null;
    }

    private static UserSkill.Level level(JsonNode body, List<FieldError> errors) {
        JsonNode value = body.path("level");
        for (UserSkill.Level level : UserSkill.Level.values()) {
            if (value.isString() && level.name().equals(value.stringValue())) {
                return level;
            }
        }
        errors.add(new FieldError("level", "Must be one of " + Arrays.toString(UserSkill.Level.values()) + "."));
        return null;
    }

    private static Integer years(JsonNode body, List<FieldError> errors) {
        JsonNode value = body.path("years");
        if (isInt(value) && value.intValue() >= 0 && value.intValue() <= MAX_YEARS) {
            return value.intValue();
        }
        errors.add(new FieldError("years", "Must be a whole number from 0 to " + MAX_YEARS + "."));
        return null;
    }

    private static boolean isInt(JsonNode value) {
        return value.isIntegralNumber() && value.canConvertToInt();
    }

    /** A 400 problem detail that lists the failing fields under "errors". */
    private static void rejectIfAny(List<FieldError> errors) {
        if (errors.isEmpty()) {
            return;
        }
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Some fields are not valid.");
        problem.setProperty("errors", errors);
        throw new ErrorResponseException(HttpStatus.BAD_REQUEST, problem, null);
    }
}
