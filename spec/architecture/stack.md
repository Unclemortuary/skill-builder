# Stack

## Backend
- Java 25
- Maven with Maven Wrapper
- Spring Boot 4.2.0
- Spring MVC with virtual threads
- Apache Commons Text for fuzzy matching

## LLM
- Anthropic Java SDK (`anthropic-java` 3.17.0)
- Claude Haiku 5.5 (`claude-haiku-5-5`)
- Native PDF input for attachments
- Built-in web search tool for learning materials

## Authentication
- Spring Security one-time-token login (email link)
- JWT in an `HttpOnly` cookie, 7-day TTL
- CSRF protection

## Data
- PostgreSQL 18, run with Docker Compose
- Spring Data JDBC
- Flyway migrations

## Frontend
- React with TypeScript and Tailwind
- daisyUI 5 (Tailwind plugin) for components and theme
- Vite
- Server-sent events for agent results
- Built into Spring Boot static resources (single application)

## Testing
- JUnit
- Testcontainers (PostgreSQL)
