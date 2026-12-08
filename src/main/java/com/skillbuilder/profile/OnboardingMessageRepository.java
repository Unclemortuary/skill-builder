package com.skillbuilder.profile;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.Repository;

/** Every query but the count of the day is limited to one account. */
interface OnboardingMessageRepository extends Repository<OnboardingMessage, Long> {

    /** In the order they were written. */
    @Query("select role, text, skills::text as skills from onboarding_messages where account_id = :accountId order by id")
    List<OnboardingMessage> findByAccountId(UUID accountId);

    @Modifying
    @Query("""
            insert into onboarding_messages (account_id, role, text, skills)
            values (:accountId, :role, :text, cast(:skills as jsonb))
            """)
    boolean insert(UUID accountId, OnboardingMessage.Role role, String text, String skills);

    @Query("select count(*) from onboarding_messages where account_id = :accountId and role = 'USER'")
    int countUserMessages(UUID accountId);

    /** Every user message starts a turn, so this counts the turns of all accounts. */
    @Query("select count(*) from onboarding_messages where role = 'USER' and created_at >= :since")
    int countUserMessagesSince(OffsetDateTime since);
}
