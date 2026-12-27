# Tomato Live — Order Dispatch & Live Tracking Backend

A Java/Spring Boot backend for food delivery, designed around asynchronous rider dispatch, transactional capacity management, live order tracking and grounded AI support. The challenge targets 50,000 orders/day in one city; sustained production throughput at that scale has not been benchmarked.

- **Live API:** https://tomato-live-backend-olpx.onrender.com
- **Swagger UI:** https://tomato-live-backend-olpx.onrender.com/docs
- **Health:** https://tomato-live-backend-olpx.onrender.com/actuator/health
- **Architecture:** [Architecture and design decisions](docs/ARCHITECTURE.md)

The public evaluation deployment uses free-tier infrastructure and may need time to wake up. Check health before starting a timed workload. This is a synthetic evaluation environment, not a real payment service.

## Features and requirements

| Requirement | Implementation |
|---|---|
| M1 — Authentication | JWT, BCrypt, four roles, ownership checks, validation and consistent errors |
| M2 — Orders | Legal state transitions, idempotency keys, event history and cancellation rules |
| M3 — Locations | Redis GEO, five-second client ping target, offline after 60 seconds |
| M4 — Dispatch | RabbitMQ worker, nearest eligible rider, 30-second offer expiry, transactional capacity reservation |
| M5 — Tracking | Authorized SSE snapshots, rider movement, status and dynamic ETA |
| M6 — Payments | HMAC-SHA256 signature verification, replay protection and payment gate |
| M7 — AI support | Spring AI/Gemini read-only order tools, grounded answers and delay classification |
| G1 — Race tests | Concurrent dispatch, offer acceptance and capacity integration tests |
| G2 — Simulator | Concurrent orders and moving riders, JSON reports and cleanup |
| Bonus — Batching | Up to two compatible orders on a shared route |
| Bonus — Surge | Demand-to-capacity-aware rider prioritization |
| Bonus — Rate limiting | Atomic Redis counters, endpoint-specific policies and HTTP 429 |

## Technology Stack

- **Programming Language:** Java 17
- **Backend Framework:** Spring Boot 4.1.4
- **REST API Framework:** Spring MVC
- **Authentication & Authorization:** Spring Security, JWT, RBAC
- **ORM:** Spring Data JPA / Hibernate
- **Database:** PostgreSQL 17
- **Database Migration:** Flyway
- **Geospatial Storage & Rate Limiting:** Redis 7.4
- **Message Broker:** RabbitMQ 4
- **Real-Time Tracking:** Server-Sent Events (SSE)
- **AI Integration:** Spring AI / Google Gemini
- **API Documentation:** Springdoc OpenAPI / Swagger
- **Build Tool:** Maven
- **Containerization:** Docker, Docker Compose
- **Automated Testing:** JUnit
- **CI/CD:** GitHub Actions
- **Load Simulation:** Python 3
## System architecture

```mermaid
flowchart TD
    Actors[Customer / Restaurant / Rider / Admin] --> API[Spring Boot REST API and SSE]
    API --> DB[(PostgreSQL)]
    API --> Redis[(Redis GEO and rate limits)]
    DB --> Outbox[Transactional outbox publisher]
    Outbox --> MQ[RabbitMQ]
    MQ --> Worker[Dispatch worker]
    Worker --> DB
    Worker --> Redis
    API --> AI[Spring AI / Gemini]
    AI --> Tools[Authorized read-only order tools]
    Tools --> DB
```

See [ARCHITECTURE.md](docs/ARCHITECTURE.md) for the detailed data model, lifecycle, dispatch and design trade-offs. The diagram above is embedded in Markdown and requires no separate image files.

## Quick start (local development)

Prerequisites: Java 17, Maven 3.9+, Docker with Compose, Python 3 and a Gemini API key. Commands below use PowerShell.

```powershell
git clone https://github.com/sanjupeddaboina/tomato-live-backend.git
cd tomato-live-backend
docker compose up -d
docker compose ps
$bytes = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($bytes)
$rng.Dispose()
$env:JWT_SECRET = [Convert]::ToBase64String($bytes)
$env:PAYMENT_WEBHOOK_SECRET = 'whsec_aiopen_r2_test'
$env:GEMINI_API_KEY = 'REPLACE_WITH_YOUR_KEY'
$env:EVAL_ENABLED = 'true'
mvn spring-boot:run
```

Local infrastructure uses PostgreSQL on 5433, Redis on 6379 and RabbitMQ on 5672 (management on 15672). The API runs on 8080. Flyway applies migrations; Hibernate validates the schema. Use `http://localhost:8080/docs` and `/actuator/health`.

### Containerized setup

```powershell
Copy-Item .env.example .env
# Edit .env: supply independent DB and RabbitMQ passwords,
# a Base64 JWT secret (at least 32 decoded bytes), payment secret and Gemini key.
# Enable EVAL_ENABLED only for synthetic evaluation.
docker compose --env-file .env -f compose.prod.yaml up -d --build --wait
docker compose --env-file .env -f compose.prod.yaml ps
```

Do not run both application instances on port 8080 simultaneously. The production Compose stack keeps infrastructure ports private and publishes only the application. Never commit `.env` or real credentials. Use the challenge's mock webhook secret only in evaluation.

### Configuration

| Variable | Purpose |
|---|---|
| DB_URL, DB_USERNAME, DB_PASSWORD | PostgreSQL connection (JDBC URL) |
| REDIS_HOST, REDIS_PORT | Local Redis connection |
| SPRING_DATA_REDIS_URL | Managed Redis connection |
| RABBITMQ_HOST, RABBITMQ_PORT, RABBITMQ_USERNAME, RABBITMQ_PASSWORD | Broker connection |
| SPRING_RABBITMQ_VIRTUALHOST, SPRING_RABBITMQ_SSL_ENABLED | Managed broker configuration |
| JWT_SECRET | Base64 signing secret, minimum 32 decoded bytes |
| PAYMENT_WEBHOOK_SECRET | HMAC verification secret |
| GEMINI_API_KEY, GEMINI_MODEL | AI provider credentials and model |
| EVAL_ENABLED | Synthetic actor provisioning; defaults to false |
| SURGE_ENABLED, RATE_LIMIT_ENABLED | Feature flags |
| SERVER_PORT | HTTP port (8080 by default) |

## Test logins and evaluation access

No shared privileged password is published in this repository. On the evaluation deployment, use `POST /api/eval/actors` with the request shown below to obtain fresh customer, restaurant and rider IDs and JWTs. These tokens provide immediate authenticated test access without a separate login. For email/password login, register a dedicated synthetic account through `/api/auth/register` and use `/api/auth/login`; consult Swagger for role-specific fields.

| Role | Test access |
|---|---|
| CUSTOMER | Evaluation customer token or registered test account |
| RESTAURANT | Evaluation restaurant token or registered test account |
| RIDER | Evaluation rider token or registered test account |
| ADMIN | Dedicated authorized test account; credentials supplied privately if required |

Admin credentials are required by the full load simulator for cleanup. The local provisioning procedure is documented in Testing and evaluation. Public admin credentials are not included here.

## API reference

All protected calls use `Authorization: Bearer <token>`. See Swagger for complete schemas and validation constraints.

| Method | Path | Purpose |
|---|---|---|
| POST | /api/auth/register | Register customer, restaurant or rider |
| POST | /api/auth/login | Authenticate |
| POST | /api/eval/actors | Provision synthetic actors when enabled |
| POST | /api/orders | Create order with Idempotency-Key |
| GET | /api/orders/{id} | Read authorized order |
| POST | /api/orders/{id}/status | Authorized state transition |
| POST | /api/riders/{id}/location | Rider location update |
| GET | /api/riders/{id}/offers | Read rider offers |
| POST | /api/riders/{id}/offers/{offerId}/accept | Accept an offer |
| POST | /api/payments/webhook | Signed mock payment event |
| GET | /api/orders/{id}/track | Authorized SSE stream |
| POST | /api/support/ask | Customer order support |
| GET | /api/support/delays?from=...&to=... | Admin delay report (ISO timestamps) |

### Evaluation walkthrough

1. POST `/api/eval/actors` without authentication (evaluation flag enabled):

```json
{"riders":1,"restaurants":1,"customers":1,"near":{"lat":17.4483,"lng":78.3915},"rider_capacity":2}
```

Response contains `riders` (id, token, capacity), `restaurants` (id, token) and `customers` (id, token). Use the corresponding actor token for each operation.

2. POST `/api/orders` as customer, with a unique `Idempotency-Key` header:

```json
{"restaurant_id":"RESTAURANT_UUID","items":[{"name":"Test meal","quantity":1,"unit_price":250}],"drop":{"lat":17.4533,"lng":78.3965}}
```

Response includes `id`, `status`, `total`. Repeat the same key and payload to verify the same order ID.

3. POST `/api/payments/webhook` with raw JSON body:

```json
{"id":"UNIQUE_EVENT_UUID","type":"payment.succeeded","data":{"order_id":"ORDER_UUID","amount":250}}
```

Header `X-Signature: t=<unix seconds>,v1=<hex digest>` where the digest is HMAC-SHA256 over `<timestamp>.<exact raw body>` using the mock secret `whsec_aiopen_r2_test`. The amount must match the order total. The simulator generates this signature. Replay and forged signatures are rejected.

4. Restaurant POSTs `{"status":"ACCEPTED"}` then `{"status":"READY"}` to the order status endpoint. READY triggers asynchronous dispatch.
5. Rider POSTs `{"lat":17.4483,"lng":78.3915}` to the location endpoint and continues pings every five seconds. GET offers returns `{"offers":[{"offer_id":"...","order_id":"..."}]}`. Accept the matching offer within 30 seconds.
6. Customer opens the tracking stream (replace placeholders):

```powershell
curl.exe -N -H "Authorization: Bearer CUSTOMER_TOKEN" -H "Accept: text/event-stream" "http://localhost:8080/api/orders/ORDER_UUID/track"
```

The stream provides an initial snapshot and updates containing order ID, status, rider location and ETA. Heartbeats keep idle streams alive. The terminal snapshot is sent before stream completion; reconnect with a fresh token if needed. Browser clients need a fetch-based SSE reader or equivalent that supports authorization headers.

7. Assigned rider transitions the order to `PICKED_UP`, publishes movement toward the drop, then transitions to `DELIVERED`. Customer can POST `/api/support/ask` with `{"order_id":"ORDER_UUID","question":"Where is my order?"}`. Ask why it is late to exercise delay classification.

## Testing and evaluation

With local infrastructure running and required environment variables set:

```powershell
mvn clean verify
```

For synthetic load tests, provision a dedicated admin in the environment being tested. Public admin registration is disabled. For a fresh isolated local evaluation database, register a dedicated customer via Swagger and promote only that account using authorized database access: `UPDATE users SET role='ADMIN', updated_at=CURRENT_TIMESTAMP WHERE email='your-test-admin@example.com' AND role='CUSTOMER';` Verify exactly one row changed and log in again. Never use this procedure to bypass authorization in another environment.

```powershell
$env:SIM_BASE_URL = 'http://127.0.0.1:8080'
$env:PAYMENT_WEBHOOK_SECRET = 'whsec_aiopen_r2_test'
python scripts/load_simulator.py --orders 200 --riders 100
python scripts/load_simulator.py --orders 300 --riders 100 --workers 16 --timeout 600
python scripts/verify_tracking_load.py
```

For the public deployment, with permission to run synthetic load:

```powershell
$env:SIM_BASE_URL = 'https://tomato-live-backend-olpx.onrender.com'
$env:PAYMENT_WEBHOOK_SECRET = 'whsec_aiopen_r2_test'
$env:SIM_HTTP_TIMEOUT = '120'
$env:SIM_HTTP_ATTEMPTS = '4'
python scripts/load_simulator.py --orders 300 --riders 100 --workers 16 --timeout 600
```

Enter the environment-specific admin credentials when prompted. Reports and manifests are written to `simulation-results/` (ignored by Git). Cleanup resolves recorded unfinished orders; do not interrupt it unnecessarily. The timeout argument applies to the delivery waiting stage, not the whole run. Do not run multiple large workloads simultaneously on the shared free deployment.

### Recorded results (27 December 2026)

| Workload | Environment | Result |
|---|---|---|
| 200 orders / 100 riders | Local | PASS |
| 300 orders / 100 riders | Local | PASS |
| 10 orders / 5 riders | Cloud | PASS |
| 50 orders / 25 riders | Cloud | PASS |
| 10 concurrent SSE streams | Local and cloud | PASS |
| 300 orders / 100 riders, final run | Cloud | PASS |

Final cloud report (developer-provided): 300 created, 300 delivered during load, submission **116.391 seconds** against 120 seconds, P95 creation latency **7.391 seconds**, observed peak accepted load **2**, zero reported errors, total elapsed **716.438 seconds**. The elapsed time includes provisioning, processing and cleanup; it is not the submission time. An earlier cloud attempt created 300 in 109.812 seconds but delivered only five during load after SSL EOF errors. Bounded safe retries and staggered polling were added before the successful run. The first failure is retained as evidence of limited headroom, not concealed.

The simulator checks observed assignments, accepted load, repeated location updates, delivery and cleanup. Database constraints and integration tests complement these checks; the report is not an exhaustive trace of every internal reservation or proof of strict five-second ping timing under overload.

## Deployment and limitations

The public single-instance backend runs on Render, with Neon PostgreSQL, Render Key Value (Redis) and CloudAMQP RabbitMQ. GitHub Actions runs Maven verification and Docker build; the configured Render deployment follows successful CI checks. The free instance has 0.15 CPU and 512 MB RAM. Cold starts, network failures and external service latency are possible. The final submission margin was only 3.609 seconds; sustained 50,000-order/day capacity and multi-instance SSE have not been established. ETA is a distance/speed estimate, not live traffic routing. Mock payment refunds are flags, not actual money transfers. Disable evaluation provisioning and replace the mock webhook secret after judging.

## AI usage log

AI assistance was used during development and documentation. The following is a phase-level disclosure, not an exhaustive timestamped prompt transcript.

| Area | AI assistance | Developer verification |
|---|---|---|
| Requirements and architecture | Requirement breakdown, module design, technology and concurrency trade-offs | Reviewed against the challenge brief |
| Backend implementation | Assisted Java, SQL migrations, configuration and API implementation | Developer integrated changes and ran builds and API checks |
| Debugging and testing | Helped diagnose errors and develop integration tests and Python simulators | Developer executed tests locally and on the public deployment |
| Deployment | Assisted Docker, CI and managed infrastructure configuration | Developer configured services and verified deployment |
| Documentation | Assisted README, architecture explanations and diagrams | Developer reviews final submission artifacts |

The application itself also uses Google Gemini through Spring AI for customer support. Read-only order tools obtain authorized order data; backend-verified facts and deterministic fallback responses prevent unsupported status claims. Runtime AI integration is separate from AI assistance used to build the project.
