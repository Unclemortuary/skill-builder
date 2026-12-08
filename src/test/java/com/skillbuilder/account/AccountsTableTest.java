package com.skillbuilder.account;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJdbcTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class AccountsTableTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    private JdbcClient jdbc;

    @Test
    void hasAUuidPrimaryKeyAndATextEmail() {
        assertThat(columnType("id")).isEqualTo("uuid");
        assertThat(columnType("email")).isEqualTo("text");
        assertThat(jdbc.sql("""
                        select k.column_name from information_schema.table_constraints c
                        join information_schema.key_column_usage k using (constraint_name)
                        where c.table_name = 'accounts' and c.constraint_type = 'PRIMARY KEY'
                        """)
                .query(String.class).list())
                .containsExactly("id");
    }

    @Test
    void refusesASecondAccountWithTheSameEmail() {
        insertAccount("alex@example.com");

        assertThatThrownBy(() -> insertAccount("alex@example.com")).isInstanceOf(DuplicateKeyException.class);
    }

    private void insertAccount(String email) {
        jdbc.sql("insert into accounts (id, email) values (?, ?)").params(UUID.randomUUID(), email).update();
    }

    private String columnType(String column) {
        return jdbc.sql("""
                        select data_type from information_schema.columns
                        where table_name = 'accounts' and column_name = ?
                        """)
                .param(column)
                .query(String.class)
                .single();
    }
}
