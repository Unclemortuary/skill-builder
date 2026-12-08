package com.skillbuilder.catalog;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Feeds the skill pickers. SecurityConfig requires a session for every /api path. */
@RestController
class CatalogController {

    private final SkillCatalog catalog;

    CatalogController(SkillCatalog catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/api/catalog/skills")
    List<Skill> skills() {
        return catalog.all();
    }
}
