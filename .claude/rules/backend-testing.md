---
paths:
  - "src/test/java/**/*.java"
  - "src/main/java/**/*.java"
---

# Backend tests

Spring Boot 4.2.0. Follow this pattern for tests that need the database. Do not use Spring Boot 3 imports or examples.

## Pattern

`User` and `UserRepository` are placeholders. Use the classes of the feature under test, and put the test in the same package so it can see package-private repositories.

```java
package com.skillbuilder.account;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

@DataJdbcTest
@Testcontainers
// Use the Testcontainer, never an in-memory replacement such as H2
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class UserRepositoryTest {

    // 'static' means the container starts once for the entire test class (fast)
    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    private UserRepository userRepository;

    @Test
    void shouldSaveAndFindUser() {
        User user = new User(null, "alex@example.com", "Alex");
        User savedUser = userRepository.save(user);

        assertThat(savedUser.getId()).isNotNull();
        assertThat(userRepository.findByEmail("alex@example.com"))
                .isPresent()
                .hasValueSatisfying(u -> assertThat(u.getName()).isEqualTo("Alex"));
    }
}
```

## Rules

- Wire containers with `@ServiceConnection`. It passes the JDBC URL, username and password to Spring, so do not override those properties by hand.
- Use JUnit Jupiter: `@Test`, `@BeforeEach`, `@Testcontainers`, `@Container`. Never JUnit 4 (`@Rule`, `@Before`). Boot 4.2.0 ships Jupiter 6, which keeps the JUnit 5 annotations.
- If a test needs a container's address, read it at runtime with `getHost()` and `getFirstMappedPort()`, or a module getter such as `getJdbcUrl()`. Never hardcode `localhost` or a port.
- Assert with AssertJ `assertThat`.
- `PathCalculator` is tested without Spring or a database.

## Test dependencies

All test scope, versions managed by the Boot BOM:

- `spring-boot-starter-data-jdbc-test`
- `spring-boot-starter-flyway-test`
- `spring-boot-testcontainers`
- `testcontainers-postgresql`
- `testcontainers-junit-jupiter`

## Anti-Patterns

- **The Boot 3 Copy** — `@DataJpaTest` (this project uses Spring Data JDBC), `org.springframework.boot.test.autoconfigure.*` imports for `@DataJdbcTest` or `@AutoConfigureTestDatabase`, `org.testcontainers.containers.PostgreSQLContainer`, or `PostgreSQLContainer<?>` (no longer generic)
