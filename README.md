# Skill Builder

## Stack

- **Java 25** with Spring Boot 4.2.0 (backend)
- **PostgreSQL 18** (database)
- **React** with TypeScript and Vite (frontend)
- **Docker** with Docker Compose (runs the database)

The full list is in [`spec/architecture/stack.md`](spec/architecture/stack.md).

## Required on your machine

- **JDK 25**
- **Node.js** (current LTS, includes npm)
- **Docker** with Docker Compose, running both for local development and for backend tests

## How to run locally

Run all commands in the project folder.

### First-time setup

Create `.env`, which holds the local secrets and is ignored by Git. This command fills it with random values and leaves an existing `.env` alone:

```
[ -f .env ] || { echo "POSTGRES_PASSWORD=$(openssl rand -hex 24)"; echo "JWT_KEY=$(openssl rand -base64 32)"; echo "ANTHROPIC_API_KEY="; } > .env
```

[`.env.example`](.env.example) describes the values. The command leaves `ANTHROPIC_API_KEY` empty: put your Anthropic API key after the `=` to switch on the onboarding assistant. Without it the assistant cannot answer, and onboarding falls back to manual entry. If you already have a `.env`, add the line yourself.

### Start the app

With Docker running:

```
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

This builds the frontend, starts PostgreSQL from `compose.yaml` and runs the app. It is ready when the output shows `Started SkillBuilderApplication`.

App URL: http://localhost:8080

The command keeps running. `Ctrl+C` stops the app and the database; the data is kept.

### Sign in

1. In a second terminal, get a link for your email. The first one creates your account:
   ```
   scripts/login-link.sh you@example.com
   ```
2. Open the printed link.

A link works once, for 15 minutes. Restarting the app cancels the links that have not been used.

## Build and test

With Docker running:

```
./mvnw test       # backend tests, on a throwaway database
./mvnw package    # tests, then packages the app into target/
```
