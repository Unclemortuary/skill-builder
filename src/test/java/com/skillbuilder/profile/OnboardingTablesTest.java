package com.skillbuilder.profile;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What the chat tables refuse and delete, whatever the application does. Every test is rolled back. */
@DataJdbcTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class OnboardingTablesTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    private JdbcClient jdbc;

    @Test
    void keepsOneChatPerAccount() {
        UUID account = accountWithChat();

        assertThatThrownBy(() -> insertChat(account, "OPEN")).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void refusesAStatusThatIsNotOpenDoneOrFailed() {
        UUID account = newAccount();

        assertThatThrownBy(() -> insertChat(account, "STUCK")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void refusesAFileThatIsOnlyPartlyThere() {
        UUID account = newAccount();

        assertThatThrownBy(() -> jdbc.sql("insert into onboarding_chats (account_id, status, file_name) "
                        + "values (?, 'OPEN', 'cv.pdf')").param(account).update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void refusesAUserMessageOver10000Characters() {
        UUID account = accountWithChat();

        assertThatThrownBy(() -> insertMessage(account, "USER", "a".repeat(10_001)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void acceptsAUserMessageOf10000CharactersAndALongAgentMessage() {
        UUID account = accountWithChat();

        insertMessage(account, "USER", "a".repeat(10_000));
        insertMessage(account, "AGENT", "a".repeat(10_001));

        assertThat(jdbc.sql("select count(*) from onboarding_messages where account_id = ?")
                .param(account).query(Integer.class).single()).isEqualTo(2);
    }

    @Test
    void refusesADraftOnAUserMessage() {
        UUID account = accountWithChat();

        assertThatThrownBy(() -> jdbc.sql("insert into onboarding_messages (account_id, role, text, skills) "
                        + "values (?, 'USER', 'hi', '[]'::jsonb)").param(account).update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deletesTheChatAndItsMessagesWithTheAccount() {
        UUID leaving = accountWithChat();
        UUID staying = accountWithChat();
        insertMessage(leaving, "USER", "hi");
        insertMessage(staying, "USER", "hi");

        jdbc.sql("delete from accounts where id = ?").param(leaving).update();

        assertThat(jdbc.sql("select account_id from onboarding_chats").query(UUID.class).list())
                .containsExactly(staying);
        assertThat(jdbc.sql("select account_id from onboarding_messages").query(UUID.class).list())
                .containsExactly(staying);
    }

    private UUID accountWithChat() {
        UUID account = newAccount();
        insertChat(account, "OPEN");
        return account;
    }

    private UUID newAccount() {
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into accounts (id, email) values (?, ?)").params(id, id + "@example.com").update();
        return id;
    }

    private void insertChat(UUID account, String status) {
        jdbc.sql("insert into onboarding_chats (account_id, status) values (?, ?)").params(account, status).update();
    }

    private void insertMessage(UUID account, String role, String text) {
        jdbc.sql("insert into onboarding_messages (account_id, role, text) values (?, ?, ?)")
                .params(account, role, text)
                .update();
    }
}
