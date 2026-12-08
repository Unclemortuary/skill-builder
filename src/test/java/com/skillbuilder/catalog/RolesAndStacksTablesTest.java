package com.skillbuilder.catalog;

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

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What the database refuses. The seeded rows are checked through the API. Every test is rolled back. */
@DataJdbcTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class RolesAndStacksTablesTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    private JdbcClient jdbc;

    @Test
    void refusesARoleNameThatDiffersOnlyInCase() {
        assertThatThrownBy(() -> jdbc.sql("insert into roles (id, name) values ('other', 'android developer')")
                .update())
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void refusesAStackNameThatDiffersOnlyInCase() {
        assertThatThrownBy(() -> jdbc.sql("insert into stacks (id, name) values ('other', 'Mern')").update())
                .isInstanceOf(DuplicateKeyException.class);
    }
}
