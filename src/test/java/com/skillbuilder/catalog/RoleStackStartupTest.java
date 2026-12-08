package com.skillbuilder.catalog;

import java.security.SecureRandom;
import java.util.Base64;

import com.skillbuilder.SkillBuilderApplication;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Starts the whole app on a database with a role that the code does not map. */
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class RoleStackStartupTest {

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Test
    void doesNotStartAndLogsTheRole(CapturedOutput output) {
        DriverManagerDataSource database = new DriverManagerDataSource(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        Flyway.configure().dataSource(database).load().migrate();
        JdbcClient.create(database).sql("insert into roles (id, name) values ('astronaut', 'Astronaut')").update();
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);

        assertThatThrownBy(() -> SpringApplication.from(SkillBuilderApplication::main)
                .with(Database.class)
                .run("--server.port=0", "--skillbuilder.jwt-key=" + Base64.getEncoder().encodeToString(key)))
                .rootCause()
                .isInstanceOf(IllegalStateException.class);

        assertThat(output).contains("Application run failed", "Role 'astronaut'");
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Database {

        @Bean
        @ServiceConnection
        PostgreSQLContainer database() {
            return postgres;
        }
    }
}
