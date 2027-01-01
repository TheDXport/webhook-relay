# Rebound

[![CI](https://github.com/TheDXport/webhook-relay/actions/workflows/ci.yml/badge.svg)](https://github.com/TheDXport/webhook-relay/actions/workflows/ci.yml)

A self-hosted webhook relay: it catches webhooks from services like Stripe and GitHub,
stores them in PostgreSQL, delivers them to your app with automatic retries,
and lets you replay any event.

## Run it locally
Requires Docker and Java 25.

```bash
docker compose up -d
./mvnw spring-boot:run
```

Health check: http://localhost:8080/actuator/health

## Tech
Java, Spring Boot, PostgreSQL, Flyway, Docker Compose

## Test
./mvnw test