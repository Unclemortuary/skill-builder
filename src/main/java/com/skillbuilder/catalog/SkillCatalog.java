package com.skillbuilder.catalog;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.apache.commons.text.similarity.DamerauLevenshteinDistance;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * The skills tree. It is read once, when the app starts: only a migration changes it, and
 * migrations run before this. A cycle in the table stops the app from starting.
 */
@Service
public class SkillCatalog {

    private static final int MAX_SEARCH_RESULTS = 10;
    /** Shorter text is found only at the start of a name: "go" is inside MongoDB, and it is not Go. */
    private static final int MIN_LENGTH_TO_FIND_INSIDE = 3;
    private static final int MIN_LENGTH_FOR_TYPO = 5;
    private static final DamerauLevenshteinDistance ONE_TYPO = new DamerauLevenshteinDistance(1);
    private static final Pattern NOT_PART_OF_A_NAME = Pattern.compile("[^\\p{L}\\p{N}+#]+");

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

    /**
     * The skills whose name matches free text, best first, at most ten. Case and punctuation do not
     * matter: "nodejs" finds Node.js. Only + and # are kept, so that C# and C++ stay apart. An exact name
     * comes first, then names that start with the text, then names that contain it, then names one typo away.
     */
    public List<Skill> search(String text) {
        String wanted = normalized(text);
        if (wanted.isEmpty()) {
            return List.of();
        }
        record Match(Skill skill, int rank) {
        }
        // The skills come sorted by name, and sorting by rank keeps that order for equal ranks
        return skills.stream()
                .map(skill -> new Match(skill, rank(normalized(skill.name()), wanted)))
                .filter(match -> match.rank() >= 0)
                .sorted(Comparator.comparingInt(Match::rank))
                .limit(MAX_SEARCH_RESULTS)
                .map(Match::skill)
                .toList();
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

    /** 0 is best, -1 is no match. */
    private static int rank(String name, String wanted) {
        if (name.equals(wanted)) {
            return 0;
        }
        if (name.startsWith(wanted)) {
            return 1;
        }
        if (wanted.length() >= MIN_LENGTH_TO_FIND_INSIDE && name.contains(wanted)) {
            return 2;
        }
        if (wanted.length() >= MIN_LENGTH_FOR_TYPO && ONE_TYPO.apply(name, wanted) == 1) {
            return 3;
        }
        return -1;
    }

    private static String normalized(String text) {
        return NOT_PART_OF_A_NAME.matcher(text.toLowerCase(Locale.ROOT)).replaceAll("");
    }
}
