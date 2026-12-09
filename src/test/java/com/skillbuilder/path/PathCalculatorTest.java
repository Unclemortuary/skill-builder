package com.skillbuilder.path;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.skillbuilder.catalog.RoleStackMatcher.Entry;
import com.skillbuilder.catalog.Skill;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Grouping and ordering of a learning path. The numbered tests are the examples of issue #7. Roles and
 * stacks are made up here, so that the tests do not break when the real mapping changes.
 */
class PathCalculatorTest {

    private static final Skill JAVASCRIPT = new Skill(7, "JavaScript", null);
    private static final Skill NODE = new Skill(33, "Node.js", 7);
    private static final Skill NEXT = new Skill(113, "Next.js", 33);
    private static final Skill TYPESCRIPT = new Skill(26, "TypeScript", 7);
    private static final Skill SQL = new Skill(92, "SQL", null);
    private static final Skill POSTGRESQL = new Skill(14, "PostgreSQL", 92);
    private static final Skill PYTHON = new Skill(75, "Python", null);
    private static final Skill DJANGO = new Skill(57, "Django", 75);
    private static final Skill DOCKER = new Skill(13, "Docker", null);
    private static final Skill AWS = new Skill(17, "AWS", null);

    private static final Entry BACKEND = entry("backend", DJANGO, POSTGRESQL, DOCKER);
    private static final Entry WEB = entry("web", NEXT);

    @Test
    void example1OneSkillGroupForALineOfSkills() {
        LearningPath path = path(List.of(), List.of(JAVASCRIPT, NODE, NEXT));

        assertThat(path).isEqualTo(new LearningPath(false, List.of(
                new LearningPath.Group("skill:113", LearningPath.Type.SKILL, "Next.js", List.of(
                        new LearningPath.Step(7, "JavaScript", null, false, List.of(33, 113)),
                        new LearningPath.Step(33, "Node.js", 7, false, List.of(113)),
                        new LearningPath.Step(113, "Next.js", 33, false, List.of()))))));
    }

    @Test
    void example2TheGroupIsNamedAfterTheLowestSkill() {
        LearningPath path = path(List.of(), List.of(JAVASCRIPT, NODE));

        assertThat(shown(path)).containsExactly("skill:33: JavaScript, Node.js");
        assertThat(path.groups().getFirst().name()).isEqualTo("Node.js");
    }

    @Test
    void example3TheGroupWithTheHigherShareLearnedComesFirst() {
        LearningPath path = path(List.of(), List.of(PYTHON, DJANGO, SQL, POSTGRESQL), SQL);

        assertThat(shown(path)).containsExactly(
                "skill:14: SQL ✓, PostgreSQL",
                "skill:57: Python, Django");
    }

    @Test
    void example4OfEqualSharesTheGroupWithLessLeftComesFirst() {
        LearningPath path = path(List.of(entry("fullstack", NEXT, TYPESCRIPT)),
                List.of(JAVASCRIPT, NODE, NEXT, TYPESCRIPT, SQL, POSTGRESQL), SQL, JAVASCRIPT, NODE);

        assertThat(shown(path)).containsExactly(
                "skill:14: SQL ✓, PostgreSQL",
                "role:fullstack: JavaScript ✓, Node.js ✓, TypeScript, Next.js");
    }

    @Test
    void example5OfEqualGroupsRolesComeBeforeSkillsAndThenByName() {
        LearningPath path = path(List.of(entry("cloud", AWS)), List.of(AWS, PYTHON, DOCKER));

        assertThat(shown(path)).containsExactly(
                "role:cloud: AWS",
                "skill:13: Docker",
                "skill:75: Python");
    }

    @Test
    void example6ASharedParentIsShownInTheFirstGroupOnly() {
        LearningPath path = path(List.of(), List.of(JAVASCRIPT, NODE, NEXT, TYPESCRIPT));

        assertThat(shown(path)).containsExactly(
                "skill:26: JavaScript, TypeScript",
                "skill:113: Node.js, Next.js");
        assertThat(path.groups().getFirst().steps().getFirst().mandatoryFor()).containsExactly(26, 33, 113);
    }

    @Test
    void example7StepsAreOrderedByDepthThenName() {
        LearningPath path = path(List.of(BACKEND), List.of(PYTHON, DJANGO, SQL, POSTGRESQL, DOCKER));

        assertThat(shown(path)).containsExactly("role:backend: Docker, Python, SQL, Django, PostgreSQL");
    }

    @Test
    void example8APickedParentOfARoleSkillGetsNoGroupOfItsOwn() {
        LearningPath path = path(List.of(WEB), List.of(JAVASCRIPT, NODE, NEXT), NEXT);

        assertThat(shown(path)).containsExactly("role:web: JavaScript, Node.js, Next.js ✓");
        assertThat(path.complete()).isFalse();
    }

    @Test
    void example9ASkillGroupCanTakeASkillFromALaterRoleGroup() {
        LearningPath path = path(List.of(WEB), List.of(JAVASCRIPT, NODE, NEXT, TYPESCRIPT), JAVASCRIPT);

        assertThat(shown(path)).containsExactly(
                "skill:26: JavaScript ✓, TypeScript",
                "role:web: Node.js, Next.js");
    }

    @Test
    void example10ASkillRemovedFromARoleIsNotShown() {
        LearningPath path = path(List.of(BACKEND), List.of(PYTHON, DJANGO, SQL, POSTGRESQL));

        assertThat(shown(path)).containsExactly("role:backend: Python, SQL, Django, PostgreSQL");
    }

    @Test
    void example11ThePathIsCompleteOnceEveryStepIsLearned() {
        LearningPath path = path(List.of(), List.of(JAVASCRIPT, NODE), JAVASCRIPT, NODE);

        assertThat(shown(path)).containsExactly("skill:33: JavaScript ✓, Node.js ✓");
        assertThat(path.complete()).isTrue();
    }

    @Test
    void example12LearnedSkillsOutsideTheGoalAreNotShown() {
        LearningPath path = path(List.of(), List.of(DOCKER), AWS);

        assertThat(shown(path)).containsExactly("skill:13: Docker");
        assertThat(path.complete()).isFalse();
    }

    @Test
    void theShareLearnedCountsBeforeTheAmountLeft() {
        // The role has 2 of 4 learned and 2 left, Docker has 0 of 1 learned and only 1 left
        LearningPath path = path(List.of(entry("fullstack", NEXT, TYPESCRIPT)),
                List.of(JAVASCRIPT, NODE, NEXT, TYPESCRIPT, DOCKER), JAVASCRIPT, NODE);

        assertThat(shown(path)).containsExactly(
                "role:fullstack: JavaScript ✓, Node.js ✓, TypeScript, Next.js",
                "skill:13: Docker");
    }

    @Test
    void ofEqualGroupsRolesComeBeforeStacksAndStacksBeforeSkills() {
        LearningPath path = PathCalculator.calculate(List.of(entry("zeta", PYTHON)), List.of(entry("beta", DOCKER)),
                List.of(PYTHON, DOCKER, AWS), Set.of(), Set.of());

        assertThat(shown(path)).containsExactly(
                "role:zeta: Python",
                "stack:beta: Docker",
                "skill:17: AWS");
        assertThat(path.groups().get(1).type()).isEqualTo(LearningPath.Type.STACK);
    }

    @Test
    void aGroupWhoseStepsAreAllShownEarlierIsDropped() {
        LearningPath path = PathCalculator.calculate(List.of(entry("cloud", DOCKER)), List.of(entry("tools", DOCKER)),
                List.of(DOCKER), Set.of(), Set.of());

        assertThat(shown(path)).containsExactly("role:cloud: Docker");
    }

    /** The mapping can change after a goal was saved. */
    @Test
    void aRoleWithNoneOfItsSkillsInTheGoalHasNoGroup() {
        LearningPath path = path(List.of(entry("cloud", AWS)), List.of(DOCKER));

        assertThat(shown(path)).containsExactly("skill:13: Docker");
    }

    @Test
    void aTickedSkillDoesNotRaiseTheShareThatOrdersItsGroup() {
        LearningPath path = pathWithTicks(List.of(), List.of(PYTHON, DJANGO, SQL, POSTGRESQL), SQL);

        assertThat(shown(path)).containsExactly(
                "skill:57: Python, Django",
                "skill:14: SQL ✓, PostgreSQL");
    }

    @Test
    void aTickedSkillStillCountsAsLeftWhenGroupsAreOrdered() {
        // Neither group has a profile skill, and Docker has the least in it
        LearningPath path = pathWithTicks(List.of(entry("fullstack", NEXT, TYPESCRIPT)),
                List.of(JAVASCRIPT, NODE, NEXT, TYPESCRIPT, DOCKER), JAVASCRIPT, NODE, NEXT, TYPESCRIPT);

        assertThat(shown(path)).containsExactly(
                "skill:13: Docker",
                "role:fullstack: JavaScript ✓, Node.js ✓, TypeScript ✓, Next.js ✓");
    }

    @Test
    void aTickedSkillDoesNotMoveASharedParentToAnotherGroup() {
        LearningPath path = pathWithTicks(List.of(), List.of(JAVASCRIPT, NODE, NEXT, TYPESCRIPT), NEXT);

        assertThat(shown(path)).containsExactly(
                "skill:26: JavaScript, TypeScript",
                "skill:113: Node.js, Next.js ✓");
    }

    private static Entry entry(String id, Skill... skills) {
        return new Entry(id, id, List.of(skills).stream().map(Skill::id).toList());
    }

    /** The learned skills were all added in the skills profile. */
    private static LearningPath path(List<Entry> roles, List<Skill> goal, Skill... learned) {
        return PathCalculator.calculate(roles, List.of(), goal, ids(learned), ids(learned));
    }

    /** The learned skills were all ticked on the Learning page. */
    private static LearningPath pathWithTicks(List<Entry> roles, List<Skill> goal, Skill... ticked) {
        return PathCalculator.calculate(roles, List.of(), goal, ids(ticked), Set.of());
    }

    private static Set<Integer> ids(Skill... skills) {
        return List.of(skills).stream().map(Skill::id).collect(Collectors.toSet());
    }

    /** One line per group, as in the issue: its id and its steps, with a tick on the learned ones. */
    private static List<String> shown(LearningPath path) {
        return path.groups().stream()
                .map(group -> group.id() + ": " + group.steps().stream()
                        .map(step -> step.learned() ? step.name() + " ✓" : step.name())
                        .collect(Collectors.joining(", ")))
                .toList();
    }
}
