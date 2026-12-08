package com.skillbuilder.goal;

import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;

/** Accounts for the goal tests, written straight to the database. */
final class TestAccounts {

    private TestAccounts() {
    }

    static UUID newAccount(JdbcClient jdbc) {
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into accounts (id, email) values (?, ?)").params(id, id + "@example.com").update();
        return id;
    }
}
