package com.skillbuilder.catalog;

/** @param parentId the skill that must be learned first, or null for a top-level skill */
public record Skill(int id, String name, Integer parentId) {
}
