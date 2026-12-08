package com.skillbuilder.catalog;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.apache.commons.text.similarity.DamerauLevenshteinDistance;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import static java.util.Map.entry;

/**
 * The roles and stacks: names from the database, skills from the maps below. They are read once,
 * when the app starts, and any disagreement between the two stops it from starting.
 *
 * <p>Matching compares free text with the names, word by word. The score of a name is the share of
 * its words found in the text.
 */
@Service
public class RoleStackMatcher {

    /** @param skillIds in the order of the mapping */
    public record Entry(String id, String name, List<Integer> skillIds) {
    }

    /** Best match first. */
    record Matches(List<Entry> roles, List<Entry> stacks) {
    }

    private static final Map<String, List<Integer>> ROLE_SKILLS = Map.ofEntries(
            entry("backend-developer", List.of(377, 92, 14, 19, 13, 71, 1203, 233)),
            entry("frontend-developer", List.of(21, 22, 7, 26, 9, 129, 1159, 452, 233)),
            entry("fullstack-developer", List.of(21, 22, 26, 9, 33, 377, 14, 13, 233)),
            entry("mobile-developer", List.of(388, 41, 42, 139, 377, 233)),
            entry("android-developer", List.of(110, 124, 56, 139, 377, 233)),
            entry("ios-developer", List.of(111, 388, 139, 377, 233)),
            entry("devops-engineer", List.of(177, 204, 97, 13, 88, 152, 72, 1183, 1285, 134, 233)),
            entry("cloud-engineer", List.of(17, 103, 133, 152, 88, 13, 204)),
            entry("site-reliability-engineer", List.of(204, 97, 88, 13, 134, 152, 52)),
            entry("data-engineer", List.of(179, 92, 75, 14, 173, 505, 17)),
            entry("data-scientist", List.of(75, 167, 173, 385, 92)),
            entry("machine-learning-engineer", List.of(385, 75, 167, 173, 13)),
            entry("ai-engineer", List.of(1574, 558, 559, 612, 1319, 75, 430)),
            entry("data-analyst", List.of(315, 92, 130, 454, 75, 173)),
            entry("bi-developer", List.of(130, 454, 92, 68, 315)),
            entry("qa-engineer", List.of(386, 414, 150, 521, 378, 74, 225)),
            entry("database-administrator", List.of(92, 14, 5, 68, 93, 204)),
            entry("system-administrator", List.of(204, 97, 743, 103, 13)),
            entry("project-manager", List.of(60, 231, 232, 225)),
            entry("product-manager", List.of(231, 232, 225, 118, 315)),
            entry("ui-ux-designer", List.of(78, 118, 21, 22)),
            entry("java-developer", List.of(56, 80, 92, 377, 71, 233)),
            entry("dotnet-developer", List.of(91, 156, 68, 377, 103, 233)),
            entry("python-developer", List.of(75, 57, 58, 430, 92, 377, 233)),
            entry("php-developer", List.of(1, 4, 5, 377, 233)),
            entry("wordpress-developer", List.of(53, 1, 5, 21, 22, 7)),
            entry("nodejs-developer", List.of(33, 49, 163, 26, 12, 377)),
            entry("go-developer", List.of(52, 377, 71, 14, 13, 88)),
            entry("flutter-developer", List.of(42, 186, 139, 388)),
            entry("react-native-developer", List.of(41, 26, 139, 388)),
            entry("power-platform-developer", List.of(749, 130, 743, 103)));

    private static final Map<String, List<Integer>> STACK_SKILLS = Map.ofEntries(
            entry("mern", List.of(12, 49, 9, 33)),
            entry("mean", List.of(12, 49, 181, 33)),
            entry("mevn", List.of(12, 49, 10, 33)),
            entry("pern", List.of(14, 49, 9, 33)),
            entry("lamp", List.of(204, 5, 1)),
            entry("t3", List.of(113, 26, 129)),
            entry("jamstack", List.of(7, 377, 21)),
            entry("vilt", List.of(10, 4, 129)),
            entry("farm", List.of(430, 9, 12)),
            entry("django-react", List.of(57, 14, 9)),
            entry("spring-boot-react", List.of(80, 14, 9)),
            entry("spring-boot-angular", List.of(80, 14, 181)),
            entry("dotnet-angular", List.of(156, 91, 68, 181)),
            entry("dotnet-azure", List.of(156, 91, 68, 103, 1491)),
            entry("aws-serverless", List.of(95, 96, 33, 377)),
            entry("flutter-firebase", List.of(42, 186, 139)),
            entry("cloud-native", List.of(13, 88, 71, 134, 152)),
            entry("pydata", List.of(75, 167, 173)),
            entry("langchain-rag", List.of(612, 558, 1319)));

    /**
     * The lowest score that is returned. One word of a two-word name is not enough, unless the other is a
     * job title. It is above the 0.6 that "react developer" scores for "React Native Developer", and below
     * the 0.63 that a mistyped "devops" scores for "DevOps Engineer".
     */
    private static final double THRESHOLD = 0.62;
    private static final int MAX_MATCHES = 3;
    /** They count half, so that "devops" alone finds "DevOps Engineer" and "developer" alone finds nothing. */
    private static final Set<String> JOB_TITLES = Set.of(
            "developer", "engineer", "manager", "administrator", "designer", "analyst", "scientist");
    private static final double JOB_TITLE_WEIGHT = 0.5;
    /** Shorter words have to be exact: one letter is all that separates MERN from MEAN. */
    private static final int MIN_LENGTH_FOR_TYPO = 5;
    /** Below 1, so that an exact word beats a mistyped one. */
    private static final double TYPO_SCORE = 0.95;
    /** One typo: a letter added, missing or wrong, or two neighbouring letters swapped. */
    private static final DamerauLevenshteinDistance ONE_TYPO = new DamerauLevenshteinDistance(1);
    private static final Pattern NOT_LETTER_OR_DIGIT = Pattern.compile("[^\\p{L}\\p{N}]+");

    private final List<Entry> roles;
    private final List<Entry> stacks;

    RoleStackMatcher(JdbcClient jdbc, SkillCatalog catalog) {
        Predicate<Integer> skillExists = id -> catalog.find(id).isPresent();
        this.roles = load(jdbc.sql("select id, name from roles"), "Role", ROLE_SKILLS, skillExists);
        this.stacks = load(jdbc.sql("select id, name from stacks"), "Stack", STACK_SKILLS, skillExists);
    }

    /** Every role, sorted by name. */
    public List<Entry> roles() {
        return roles;
    }

    /** Every stack, sorted by name. */
    public List<Entry> stacks() {
        return stacks;
    }

    Matches match(String text) {
        Set<String> words = wordsOfText(text);
        return new Matches(best(roles, words), best(stacks, words));
    }

    /** Throws if the database and the mapping disagree, or if a mapping is broken. */
    static void check(String kind, Set<String> inDatabase, Map<String, List<Integer>> mapping,
            Predicate<Integer> skillExists) {
        for (String id : inDatabase) {
            require(mapping.containsKey(id), kind, id, "is in the database but has no skill mapping");
        }
        mapping.forEach((id, skillIds) -> {
            require(inDatabase.contains(id), kind, id, "has a skill mapping but is not in the database");
            require(!skillIds.isEmpty(), kind, id, "has no skills in its mapping");
            Set<Integer> seen = new HashSet<>();
            for (Integer skillId : skillIds) {
                require(seen.add(skillId), kind, id, "maps skill id " + skillId + " twice");
                require(skillExists.test(skillId), kind, id, "maps unknown skill id " + skillId);
            }
        });
    }

    private static void require(boolean condition, String kind, String id, String problem) {
        if (!condition) {
            throw new IllegalStateException(kind + " '" + id + "' " + problem);
        }
    }

    private static List<Entry> load(JdbcClient.StatementSpec query, String kind,
            Map<String, List<Integer>> mapping, Predicate<Integer> skillExists) {
        Map<String, String> names = query
                .query((row, number) -> entry(row.getString("id"), row.getString("name")))
                .list()
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        check(kind, names.keySet(), mapping, skillExists);
        return names.entrySet().stream()
                .map(row -> new Entry(row.getKey(), row.getValue(), mapping.get(row.getKey())))
                .sorted(Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private static List<Entry> best(List<Entry> entries, Set<String> words) {
        record Scored(Entry entry, double score) {
        }
        // The entries come sorted by name, and sorting by score keeps that order for equal scores
        return entries.stream()
                .map(candidate -> new Scored(candidate, score(candidate.name(), words)))
                .filter(scored -> scored.score() >= THRESHOLD)
                .sorted(Comparator.comparingDouble(Scored::score).reversed())
                .limit(MAX_MATCHES)
                .map(Scored::entry)
                .toList();
    }

    private static double score(String name, Set<String> words) {
        List<String> nameWords = wordsOfName(name);
        double[] similarities = nameWords.stream().mapToDouble(word -> similarity(word, words)).toArray();
        // Two words of the name written as one in the text, like "Springboot", count as both found
        for (int i = 1; i < nameWords.size(); i++) {
            if (words.contains(nameWords.get(i - 1) + nameWords.get(i))) {
                similarities[i - 1] = 1;
                similarities[i] = 1;
            }
        }
        double found = 0;
        double total = 0;
        for (int i = 0; i < nameWords.size(); i++) {
            double weight = JOB_TITLES.contains(nameWords.get(i)) ? JOB_TITLE_WEIGHT : 1;
            found += weight * similarities[i];
            total += weight;
        }
        return found / total;
    }

    private static double similarity(String nameWord, Set<String> words) {
        if (words.contains(nameWord)) {
            return 1;
        }
        boolean mistyped = nameWord.length() >= MIN_LENGTH_FOR_TYPO
                && words.stream().anyMatch(word -> ONE_TYPO.apply(nameWord, word) == 1);
        return mistyped ? TYPO_SCORE : 0;
    }

    /**
     * Punctuation inside a word is dropped: "Node.js" is "nodejs" and "Django + React" has two words.
     * So has ".NET on Azure": "on" says nothing about the stack.
     */
    private static List<String> wordsOfName(String name) {
        return Arrays.stream(name.toLowerCase(Locale.ROOT).split(" "))
                .map(word -> NOT_LETTER_OR_DIGIT.matcher(word).replaceAll(""))
                .filter(word -> !word.isEmpty() && !word.equals("on"))
                .toList();
    }

    /**
     * Punctuation separates words here. Each pair of neighbours is also joined, so that "node.js"
     * and "full stack" are found as "nodejs" and "fullstack".
     */
    private static Set<String> wordsOfText(String text) {
        List<String> words = new ArrayList<>(
                Arrays.asList(NOT_LETTER_OR_DIGIT.split(text.toLowerCase(Locale.ROOT))));
        words.removeIf(String::isEmpty);
        Set<String> result = new HashSet<>(words);
        for (int i = 1; i < words.size(); i++) {
            result.add(words.get(i - 1) + words.get(i));
        }
        return result;
    }
}
