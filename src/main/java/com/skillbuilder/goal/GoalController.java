package com.skillbuilder.goal;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import com.skillbuilder.catalog.RoleStackMatcher;
import com.skillbuilder.catalog.SkillCatalog;
import com.skillbuilder.web.InvalidFieldsException;
import com.skillbuilder.web.InvalidFieldsException.FieldError;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

/**
 * The signed-in user's goal. SecurityConfig requires a session for every /api path.
 *
 * <p>The body is checked on the raw JSON: converting it to Java types first would accept values such
 * as "113" or 113.5 as skill ids, and would report only the first wrong field.
 */
@RestController
class GoalController {

    private static final String GOAL_PATH = "/api/goal";
    private static final int MAX_SUMMARY_LENGTH = 2000;

    private record Picks(Set<String> roleIds, Set<String> stackIds, Set<Integer> skillIds) {
    }

    private final GoalService goals;
    private final SkillCatalog catalog;
    private final RoleStackMatcher rolesAndStacks;

    GoalController(GoalService goals, SkillCatalog catalog, RoleStackMatcher rolesAndStacks) {
        this.goals = goals;
        this.catalog = catalog;
        this.rolesAndStacks = rolesAndStacks;
    }

    @PostMapping("/api/goal/preview")
    GoalService.Preview preview(@RequestBody JsonNode body) {
        List<FieldError> errors = new ArrayList<>();
        Picks picks = picks(body, errors);
        InvalidFieldsException.throwIfAny(errors);
        if (picks.roleIds().isEmpty() && picks.stackIds().isEmpty() && picks.skillIds().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "pick at least one role, stack or skill");
        }

        return goals.preview(picks.roleIds(), picks.stackIds(), picks.skillIds());
    }

    @GetMapping(GOAL_PATH)
    GoalService.SavedGoal goal(@AuthenticationPrincipal Jwt jwt) {
        return goals.find(accountId(jwt)).orElseThrow(GoalController::noGoal);
    }

    @PostMapping(GOAL_PATH)
    @ResponseStatus(HttpStatus.CREATED)
    GoalService.SavedGoal create(@AuthenticationPrincipal Jwt jwt, @RequestBody JsonNode body) {
        return goals.create(accountId(jwt), draft(body))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "There is a goal already."));
    }

    @PutMapping(GOAL_PATH)
    GoalService.SavedGoal replace(@AuthenticationPrincipal Jwt jwt, @RequestBody JsonNode body) {
        return goals.replace(accountId(jwt), draft(body)).orElseThrow(GoalController::noGoal);
    }

    private static UUID accountId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }

    private static ResponseStatusException noGoal() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "There is no goal yet.");
    }

    @ExceptionHandler
    ErrorResponse refused(GoalService.InvalidGoalException invalid) {
        return problem(new ArrayList<>(), invalid.violations);
    }

    /**
     * The goal in the body. The service checks the rules when saving it. If a field is not valid it is
     * never saved, so the rules it breaks are listed here, in the same answer as the field.
     */
    private GoalService.Draft draft(JsonNode body) {
        List<FieldError> errors = new ArrayList<>();
        String summary = summary(body, errors);
        int errorsBeforeIds = errors.size();
        Picks picks = picks(body, errors);
        boolean idsValid = errors.size() == errorsBeforeIds;
        GoalService.Draft draft =
                new GoalService.Draft(summary, picks.roleIds(), picks.stackIds(), picks.skillIds());
        if (errors.isEmpty()) {
            return draft;
        }
        if (idsValid) {
            throw problem(errors, goals.violations(draft));
        }
        // With wrong ids, only an empty skill list can still be judged
        JsonNode skillList = body.path("skillIds");
        if (skillList.isArray() && skillList.isEmpty()) {
            throw problem(errors, goals.violations(new GoalService.Draft(summary, Set.of(), Set.of(), Set.of())));
        }
        throw InvalidFieldsException.of(errors, Map.of());
    }

    /** One answer for the fields that are not valid and the rules that are broken. */
    private static InvalidFieldsException problem(List<FieldError> errors, GoalService.Violations violations) {
        Map<String, Object> details = new LinkedHashMap<>();
        if (violations.noSkills()) {
            errors.add(new FieldError("skillIds", "Must not be empty."));
        }
        addWithoutSkills("roleIds", "rolesWithoutSkills", violations.rolesWithoutSkills(), errors, details);
        addWithoutSkills("stackIds", "stacksWithoutSkills", violations.stacksWithoutSkills(), errors, details);
        if (!violations.missingParents().isEmpty()) {
            errors.add(new FieldError("skillIds", "mandatory skill removal not allowed"));
            details.put("missingParents", violations.missingParents());
        }
        return InvalidFieldsException.of(errors, details);
    }

    private static void addWithoutSkills(String field, String property, List<String> ids,
            List<FieldError> errors, Map<String, Object> details) {
        if (!ids.isEmpty()) {
            errors.add(new FieldError(field, "No skills left for: " + String.join(", ", ids) + "."));
            details.put(property, ids);
        }
    }

    /** Trimmed, or null if it is missing or blank. Adds an error if it is not a short enough text. */
    private static String summary(JsonNode body, List<FieldError> errors) {
        JsonNode value = body.path("summary");
        if (value.isMissingNode() || value.isNull()) {
            return null;
        }
        if (value.isString()) {
            String summary = value.stringValue().strip();
            if (summary.length() <= MAX_SUMMARY_LENGTH) {
                return summary.isEmpty() ? null : summary;
            }
        }
        errors.add(new FieldError("summary", "Must be a text of at most " + MAX_SUMMARY_LENGTH + " characters."));
        return null;
    }

    private Picks picks(JsonNode body, List<FieldError> errors) {
        return new Picks(
                ids(body, "roleIds", JsonNode::isString, JsonNode::stringValue,
                        existsIn(rolesAndStacks.roles()), errors),
                ids(body, "stackIds", JsonNode::isString, JsonNode::stringValue,
                        existsIn(rolesAndStacks.stacks()), errors),
                ids(body, "skillIds", GoalController::isInt, JsonNode::intValue,
                        id -> catalog.find(id).isPresent(), errors));
    }

    /** The ids of one list, each once. Adds an error if it is not a list of known ids. */
    private static <T> Set<T> ids(JsonNode body, String field, Predicate<JsonNode> hasType,
            Function<JsonNode, T> value, Predicate<T> exists, List<FieldError> errors) {
        JsonNode list = body.path(field);
        if (!list.isArray() || !list.values().stream().allMatch(hasType)) {
            errors.add(new FieldError(field, "Must be a list of ids."));
            return Set.of();
        }
        Set<T> ids = list.values().stream().map(value).collect(Collectors.toCollection(LinkedHashSet::new));
        List<T> unknown = ids.stream().filter(exists.negate()).toList();
        if (!unknown.isEmpty()) {
            errors.add(new FieldError(field,
                    "Unknown ids: " + unknown.stream().map(String::valueOf).collect(Collectors.joining(", ")) + "."));
        }
        return ids;
    }

    private static Predicate<String> existsIn(List<RoleStackMatcher.Entry> entries) {
        return id -> entries.stream().anyMatch(entry -> entry.id().equals(id));
    }

    private static boolean isInt(JsonNode value) {
        return value.isIntegralNumber() && value.canConvertToInt();
    }
}
