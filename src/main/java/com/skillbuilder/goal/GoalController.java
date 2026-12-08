package com.skillbuilder.goal;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import com.skillbuilder.catalog.RoleStackMatcher;
import com.skillbuilder.catalog.SkillCatalog;
import com.skillbuilder.web.InvalidFieldsException;
import com.skillbuilder.web.InvalidFieldsException.FieldError;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

/**
 * The user's goal. SecurityConfig requires a session for every /api path.
 *
 * <p>The body is checked on the raw JSON: converting it to Java types first would accept values such
 * as "113" or 113.5 as skill ids, and would report only the first wrong field.
 */
@RestController
class GoalController {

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
        Set<String> roleIds = ids(body, "roleIds", JsonNode::isString, JsonNode::stringValue,
                existsIn(rolesAndStacks.roles()), errors);
        Set<String> stackIds = ids(body, "stackIds", JsonNode::isString, JsonNode::stringValue,
                existsIn(rolesAndStacks.stacks()), errors);
        Set<Integer> skillIds = ids(body, "skillIds", GoalController::isInt, JsonNode::intValue,
                id -> catalog.find(id).isPresent(), errors);
        InvalidFieldsException.throwIfAny(errors);
        if (roleIds.isEmpty() && stackIds.isEmpty() && skillIds.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "pick at least one role, stack or skill");
        }

        return goals.preview(roleIds, stackIds, skillIds);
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
