package com.skillbuilder.goal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.Repository;

/** Every query is limited to one account. */
interface GoalRepository extends Repository<Goal, UUID> {

    @Query("select summary, created_at, updated_at from goals where account_id = :accountId")
    Optional<Goal> find(UUID accountId);

    /** False if there is a goal already. The database settles two requests arriving at once. */
    @Modifying
    @Query("insert into goals (account_id, summary) values (:accountId, :summary) on conflict (account_id) do nothing")
    boolean insert(UUID accountId, String summary);

    /**
     * False if there is no goal. It locks the goal until the transaction ends, so a second change of
     * the same goal waits here.
     */
    @Modifying
    @Query("update goals set summary = :summary, updated_at = now() where account_id = :accountId")
    boolean update(UUID accountId, String summary);

    @Query("select role_id from goal_roles where account_id = :accountId")
    List<String> roleIds(UUID accountId);

    @Query("select stack_id from goal_stacks where account_id = :accountId")
    List<String> stackIds(UUID accountId);

    @Query("select skill_id from goal_skills where account_id = :accountId")
    List<Integer> skillIds(UUID accountId);

    @Modifying
    @Query("insert into goal_roles (account_id, role_id) values (:accountId, :roleId)")
    void addRole(UUID accountId, String roleId);

    @Modifying
    @Query("insert into goal_stacks (account_id, stack_id) values (:accountId, :stackId)")
    void addStack(UUID accountId, String stackId);

    @Modifying
    @Query("insert into goal_skills (account_id, skill_id) values (:accountId, :skillId)")
    void addSkill(UUID accountId, int skillId);

    @Modifying
    @Query("delete from goal_roles where account_id = :accountId")
    void removeRoles(UUID accountId);

    @Modifying
    @Query("delete from goal_stacks where account_id = :accountId")
    void removeStacks(UUID accountId);

    @Modifying
    @Query("delete from goal_skills where account_id = :accountId")
    void removeSkills(UUID accountId);
}
