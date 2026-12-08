package com.skillbuilder.profile;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.Repository;

/** Every query is limited to one account. The writes answer whether a row was written. */
interface UserSkillRepository extends Repository<UserSkill, Integer> {

    @Query("select skill_id, level, years from user_skills where account_id = :accountId")
    List<UserSkill> findByAccountId(UUID accountId);

    /** False if the skill is already there. The database settles two requests arriving at once. */
    @Modifying
    @Query("""
            insert into user_skills (account_id, skill_id, level, years)
            values (:accountId, :skillId, :level, :years)
            on conflict (account_id, skill_id) do nothing
            """)
    boolean insert(UUID accountId, int skillId, UserSkill.Level level, int years);

    @Modifying
    @Query("""
            update user_skills set level = :level, years = :years, updated_at = now()
            where account_id = :accountId and skill_id = :skillId
            """)
    boolean update(UUID accountId, int skillId, UserSkill.Level level, int years);

    @Modifying
    @Query("delete from user_skills where account_id = :accountId and skill_id = :skillId")
    boolean delete(UUID accountId, int skillId);
}
