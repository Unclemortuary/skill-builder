package com.skillbuilder.profile;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.Repository;

/** Every query is limited to one account. */
interface OnboardingChatRepository extends Repository<OnboardingChat, UUID> {

    /** The file as it is stored. It is read only when the agent needs it. */
    record StoredFile(byte[] fileContent) {
    }

    @Query("select status, file_name, file_pages from onboarding_chats where account_id = :accountId")
    Optional<OnboardingChat> find(UUID accountId);

    @Query("select file_content from onboarding_chats where account_id = :accountId and file_content is not null")
    Optional<StoredFile> findFile(UUID accountId);

    /** False if the account has a chat already. */
    @Modifying
    @Query("""
            insert into onboarding_chats (account_id, status, file_name, file_content, file_pages)
            values (:accountId, 'OPEN', :fileName, :fileContent, :filePages)
            on conflict (account_id) do nothing
            """)
    boolean insert(UUID accountId, String fileName, byte[] fileContent, Integer filePages);

    /** False if the chat has a file already. */
    @Modifying
    @Query("""
            update onboarding_chats set file_name = :fileName, file_content = :fileContent, file_pages = :filePages
            where account_id = :accountId and file_name is null
            """)
    boolean attachFile(UUID accountId, String fileName, byte[] fileContent, int filePages);

    /** Only an open chat changes. */
    @Modifying
    @Query("update onboarding_chats set status = :status where account_id = :accountId and status = 'OPEN'")
    boolean finish(UUID accountId, OnboardingChat.Status status);
}
