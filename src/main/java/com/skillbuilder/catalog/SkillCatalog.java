package com.skillbuilder.catalog;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * The skills tree. It is read once, when the app starts: only a migration changes it, and
 * migrations run before this. A cycle in the table stops the app from starting.
 */
@Service
public class SkillCatalog {

    private final List<Skill> skills;
    private final Map<Integer, Skill> byId;

    SkillCatalog(JdbcClient jdbc) {
        this.skills = jdbc.sql("select id, name, parent_id from skills")
                .query(Skill.class)
                .list()
                .stream()
                .sorted(Comparator.comparing(Skill::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
        this.byId = skills.stream().collect(Collectors.toMap(Skill::id, Function.identity()));
        // Walking up from every skill finds any cycle
        skills.forEach(this::ancestorsOf);
    }

    /** Every skill, sorted by name. */
    public List<Skill> all() {
        return skills;
    }

    public Optional<Skill> find(int id) {
        return Optional.ofNullable(byId.get(id));
    }

    /** The parent, the parent's parent and so on, nearest first. Empty if there is no such skill. */
    public Optional<List<Skill>> ancestors(int id) {
        return find(id).map(this::ancestorsOf);
    }

    private List<Skill> ancestorsOf(Skill skill) {
        List<Skill> line = new ArrayList<>();
        line.add(skill);
        Skill current = skill;
        while (current.parentId() != null) {
            current = byId.get(current.parentId());
            int seenAt = line.indexOf(current);
            line.add(current);
            if (seenAt >= 0) {
                throw new IllegalStateException("The skills table has a cycle: " + line.subList(seenAt, line.size())
                        .stream()
                        .map(Skill::name)
                        .collect(Collectors.joining(" -> ")));
            }
        }
        return List.copyOf(line.subList(1, line.size()));
    }
}
