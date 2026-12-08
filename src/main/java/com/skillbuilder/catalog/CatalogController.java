package com.skillbuilder.catalog;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Feeds the skill, role and stack pickers. SecurityConfig requires a session for every /api path. */
@RestController
class CatalogController {

    private static final int MAX_TEXT_LENGTH = 500;

    private final SkillCatalog catalog;
    private final RoleStackMatcher rolesAndStacks;

    CatalogController(SkillCatalog catalog, RoleStackMatcher rolesAndStacks) {
        this.catalog = catalog;
        this.rolesAndStacks = rolesAndStacks;
    }

    @GetMapping("/api/catalog/skills")
    List<Skill> skills() {
        return catalog.all();
    }

    @GetMapping("/api/catalog/roles")
    List<RoleStackMatcher.Entry> roles() {
        return rolesAndStacks.roles();
    }

    @GetMapping("/api/catalog/stacks")
    List<RoleStackMatcher.Entry> stacks() {
        return rolesAndStacks.stacks();
    }

    /** A request without q is answered with 400 by Spring itself. */
    @GetMapping("/api/catalog/matches")
    RoleStackMatcher.Matches matches(@RequestParam("q") String text) {
        if (text.isBlank() || text.length() > MAX_TEXT_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Parameter 'q' must have 1 to " + MAX_TEXT_LENGTH + " characters and not be blank.");
        }
        return rolesAndStacks.match(text);
    }
}
