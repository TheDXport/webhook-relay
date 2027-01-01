# Rebound

[![CI](https://github.com/TheDXport/webhook-relay/actions/workflows/ci.yml/badge.svg)](https://github.com/TheDXport/webhook-relay/actions/workflows/ci.yml)
![Java 25](https://img.shields.io/badge/Java-25-orange)
![Spring Boot 4](https://img.shields.io/badge/Spring%20Boot-4.2-brightgreen)
![PostgreSQL 17](https://img.shields.io/badge/PostgreSQL-17-blue)

**A self-hosted webhook relay.** Rebound catches webhooks from services like Stripe and GitHub, stores every one in PostgreSQL, delivers them to your app with automatic retries, and lets you replay any event with one API call. Your app can crash, redeploy or have a bug, and no webhook is lost.

**Live demo:** [webhook-relay-toq1.onrender.com](https://webhook-relay-toq1.onrender.com) (opens the API docs; free tier, so the first request can take about a minute while it wakes up)

---

## Why it exists

Webhook senders give you one shot. If your app is down or returns an error when Stripe calls, you're left digging through dashboards to find and resend what you missed. Rebound sits in front of your app:

1. It **answers the sender in milliseconds** (`202 Accepted`), so the sender never times out.
2. It **saves the event first**, then delivers it in the background.
3. If delivery fails, it **retries with growing waits** and keeps a full history of every attempt.
4. Once your app is fixed, you **replay** one event or every failed one.

## Features

- **Catch URLs:** create a unique public URL per integration (`/hooks/{token}`), each forwarding to its own target.
- **Durable storage:** headers, the raw body and parsed JSON (JSONB) are kept for every event.
- **Background delivery** with a Postgres job queue (`SELECT ... FOR UPDATE SKIP LOCKED`), safe to run with several workers.
- **Exponential backoff:** retries after 10 s, 30 s, 2 min, 10 min and 1 h, then the job is marked `DEAD`.
- **Replay:** resend one event (optionally to a different URL) or bulk-replay every dead event. Replays add a new job, so history is never overwritten.
- **Signature checks:** verifies Stripe (`Stripe-Signature`, with a 5-minute replay window) and GitHub (`X-Hub-Signature-256`) HMAC-SHA256 signatures with constant-time comparison. Forged events are stored for auditing but never delivered.
- **API keys:** the management API requires an `X-API-Key` header. Only SHA-256 hashes of keys are stored.
- **Rate limiting:** a token bucket per catch URL (20-request burst, refilling at 10 per second) returns `429` under floods.
- **Consistent JSON errors** from a global exception handler. Stack traces are never returned.
- **Interactive API docs** with OpenAPI and Swagger UI.

## Architecture

```mermaid
flowchart LR
    S["Stripe / GitHub"] -->|"POST /hooks/{token}"| API["Rebound API<br/>(Spring Boot)"]
    API -->|"save event + job<br/>(one transaction)"| DB[("PostgreSQL<br/>events · jobs · attempts")]
    API -->|"202 Accepted"| S
    W["Delivery worker<br/>(every 2 s)"] -->|"claim due jobs<br/>SKIP LOCKED"| DB
    W -->|"POST original body"| T["Your app"]
    W -->|"record attempt,<br/>schedule retry or DEAD"| DB
    U["You"] -->|"/api/... + X-API-Key<br/>search, replay"| API
```

The API never calls your app directly. It saves the event and a delivery job in one transaction and replies right away. A separate worker claims due jobs, sends them, and records each attempt. That split is what makes retries and replays possible.

### Data model

| Table | What it stores |
| --- | --- |
| `endpoints` | Each catch URL: name, unique token, target URL, optional signing secret, active flag |
| `events` | Every webhook as it arrived: headers (JSONB), raw body, parsed body (JSONB), signature result |
| `delivery_jobs` | The work queue: status (`PENDING`, `SUCCEEDED`, `DEAD`), attempt count, next attempt time |
| `delivery_attempts` | One row per try: status code, duration, error |
| `api_keys` | SHA-256 hashes of API keys |

The schema is managed by a Flyway migration ([`V1__init_schema.sql`](src/main/resources/db/migration/V1__init_schema.sql)) and includes a partial index on due `PENDING` jobs, so the worker's query stays fast as history grows.

## Tech stack

| Area | Tools |
| --- | --- |
| Language and framework | Java 25, Spring Boot 4 (Web MVC, Data JPA, Validation, Actuator) |
| Database | PostgreSQL 17, Flyway migrations, JSONB |
| Background jobs | `@Scheduled` worker over a Postgres queue with `SKIP LOCKED` |
| Security | API key filter, HMAC-SHA256 signatures, Bucket4j rate limiting |
| API docs | springdoc OpenAPI, Swagger UI |
| Testing | JUnit 5, AssertJ, MockMvc, Awaitility, Testcontainers |
| Containers | Multi-stage Dockerfile (non-root), Docker Compose |
| CI/CD | GitHub Actions, GitHub Container Registry (amd64 and arm64 images), Render |

## Quick start

You need [Docker](https://www.docker.com/products/docker-desktop/). Nothing else: Java and Maven run inside the build.

```bash
git clone https://github.com/TheDXport/webhook-relay.git
cd webhook-relay
docker compose up -d --build
```

This starts three containers: the app on port 8080, PostgreSQL, and an echo app on port 9000 that plays the part of "your app". On first start, the app prints an API key once. Save it:

```bash
docker compose logs app | grep rk_
```

Then open **http://localhost:8080** for the Swagger UI, click **Authorize**, and paste your key.

Or pull the published image instead of building it:

```bash
docker pull ghcr.io/thedxport/webhook-relay:latest
```

## Try it

```bash
KEY=rk_your_key_here

# 1. Create a catch URL that forwards to the echo app
TOKEN=$(curl -s -X POST localhost:8080/api/endpoints \
  -H "X-API-Key: $KEY" -H 'Content-Type: application/json' \
  -d '{"name":"demo","targetUrl":"http://target:8080/hook"}' \
  | sed -E 's/.*\/hooks\/([^"]+)".*/\1/')

# 2. Send it a webhook, the way Stripe would
curl -X POST localhost:8080/hooks/$TOKEN \
  -H 'Content-Type: application/json' -d '{"type":"payment_intent.succeeded"}'
# -> {"eventId":1}

# 3. See the event and its delivery history
curl localhost:8080/api/events/1 -H "X-API-Key: $KEY"

# 4. Send it again
curl -X POST localhost:8080/api/events/1/replay -H "X-API-Key: $KEY"
```

To watch retries, stop the echo app (`docker compose stop target`), send a webhook, then start it again (`docker compose start target`). The next retry delivers it.

## API

All `/api/**` routes need an `X-API-Key` header. Full request and response details are in the Swagger UI.

| Method | Path | What it does |
| --- | --- | --- |
| `POST` | `/api/endpoints` | Create a catch URL (name, target URL, optional signing secret) |
| `GET` | `/api/endpoints` | List catch URLs |
| `DELETE` | `/api/endpoints/{id}` | Turn a catch URL off |
| `POST` | `/hooks/{token}` | **Public.** Receive a webhook; replies `202` right away |
| `GET` | `/api/events` | Search events by `endpointId`, `status`, `from` and `to`, paged |
| `GET` | `/api/events/{id}` | One event with headers, body, jobs and every attempt |
| `POST` | `/api/events/{id}/replay` | Resend one event, optionally to another `targetUrl` |
| `POST` | `/api/events/replay` | Resend every event whose delivery went `DEAD` |
| `GET` | `/actuator/health` | Health check |

Errors always have the same shape:

```json
{"timestamp":"2027-01-01T02:00:00Z","status":400,"error":"Bad Request","message":"Validation failed","path":"/api/endpoints","fieldErrors":{"targetUrl":"must be a valid URL"}}
```

## Testing

```bash
./mvnw test
```

27 tests, and Docker must be running. Integration tests start a throwaway PostgreSQL with Testcontainers, so they never touch your local data.

| Kind | What's covered |
| --- | --- |
| Unit | Backoff schedule; Stripe and GitHub signatures (valid, tampered, expired, wrong secret, missing) |
| Integration | Catch and deliver; fail then retry; six failures to `DEAD` then bulk replay; single replay; forged webhook stored but never delivered; API key required |
| Error handling | Validation errors, bad ids, broken JSON, unknown events, unknown paths |

The integration tests run the whole app, including the background worker, against a fake target whose response code the test controls.

## CI/CD

Every push and pull request runs [GitHub Actions](.github/workflows/ci.yml):

1. **build:** compile and run all 27 tests on Java 25.
2. **docker** (pushes to `main` only, after tests pass): build a multi-platform image (`linux/amd64`, `linux/arm64`) and publish it to GitHub Container Registry, tagged `latest` and with the commit SHA.

Render redeploys the live demo from `main` on every push.

## Configuration

Every setting can be overridden with an environment variable. The defaults are for local development.

| Variable | Default | Purpose |
| --- | --- | --- |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5432/webhook_relay` | Database (JDBC form) |
| `SPRING_DATASOURCE_USERNAME` | `relay` | Database user |
| `SPRING_DATASOURCE_PASSWORD` | `relay` | Database password |
| `PORT` | `8080` | HTTP port (set automatically by hosts like Render) |

## Project structure

```
src/main/java/com/xin/webhookrelay/
├── api/          REST controllers, request/response records, global error handler
├── config/       OpenAPI (Swagger) and web configuration
├── delivery/     Worker, job processing, HTTP sender, retry policy
├── domain/       JPA entities: Endpoint, Event, DeliveryJob, DeliveryAttempt, ApiKey
├── repository/   Spring Data repositories, including the SKIP LOCKED job query
├── security/     API key filter, signature verifier, rate limiter
└── service/      Ingest, endpoint and replay logic
src/main/resources/db/migration/   Flyway schema
src/test/java/...                   Unit and Testcontainers integration tests
```

## Design decisions

- **Save first, deliver later.** The catch URL does one database write and replies `202`. A slow or broken target can never make the sender time out.
- **The queue lives in PostgreSQL.** `FOR UPDATE SKIP LOCKED` lets several workers pull jobs without grabbing the same one, with no extra broker to run. A dedicated queue becomes worth it only at much higher volume.
- **Replays never edit history.** Each replay is a new job, so you can always see what failed, when and why.
- **The raw body is kept as text as well as JSONB.** Signatures are computed over the exact bytes received, and JSONB normalises key order and whitespace.
- **Forged webhooks are stored, not dropped.** They get no delivery job and return `401`, but stay visible for auditing.