
# Tomato Live — Project State

## 1. Project Objective

Build a scalable food delivery dispatch and live tracking
backend capable of supporting 50,000 orders per day.

Cover all mandatory, good-to-have and bonus requirements
of the hackathon.

## 2. Technology Stack

- Java 17.0.12
- Spring Boot 4.1.4
- Maven 3.9.12
- Spring Web MVC
- Spring Data JPA and Hibernate
- Spring Security and JWT
- PostgreSQL 17
- Redis 7.4
- RabbitMQ 4
- Flyway
- Server-Sent Events (SSE)
- Spring AI (planned)
- Springdoc OpenAPI (planned)
- JUnit, Mockito and Testcontainers (planned testing)
- Docker Compose
- Git and GitHub
- GitHub Actions (planned)

## 3. Architecture

Modular monolith with layered business modules.

Base package: com.tomato.live

Modules:
- common
- auth
- actor
- order
- payment
- location
- dispatch
- tracking
- support
- outbox
- eval

## 4. Local Infrastructure

| Service | Host Port | Status |
|---------|-----------|--------|
| Spring Boot | 8080 | Verified |
| PostgreSQL | 5433 | Healthy |
| Redis | 6379 | Healthy |
| RabbitMQ | 5672 | Healthy |
| RabbitMQ Management | 15672 | Container healthy |

PostgreSQL database: tomato_live

PostgreSQL internal container port: 5432

## 5. Implementation Progress

### Phase 0 — Project Initialization

- [x] 0.1 Environment verification
- [x] 0.2 Spring Boot project initialization
- [x] 0.3 Docker Compose configuration
- [x] 0.4 Core Maven dependency verification
- [x] 0.5 Application configuration
- [x] 0.6 Package structure
- [x] 0.7 Git initialization and documentation
### Phase 1 — Database and Authentication

- [ ] Flyway database schema
- [ ] JPA entities
- [ ] Enumerations
- [ ] Repositories
- [ ] Global exception handling
- [ ] Request validation
- [ ] JWT authentication
- [ ] Role-based authorization
- [ ] Actor management
- [ ] Evaluation actor API
- [ ] Authentication and authorization tests

### Phase 2 — Orders, Payments and Outbox

- [ ] Order creation
- [ ] Order lifecycle validation
- [ ] Idempotency keys
- [ ] Order retrieval
- [ ] Payment webhook signature verification
- [ ] Payment replay protection
- [ ] Payment validation
- [ ] Transactional outbox
- [ ] Order and payment tests

### Phase 3 — Rider Location

- [ ] Rider location API
- [ ] Redis GEO integration
- [ ] Atomic location updates
- [ ] Online and offline detection
- [ ] Nearest-rider search
- [ ] Location tests

### Phase 4 — Asynchronous Dispatch

- [ ] RabbitMQ exchanges and queues
- [ ] Outbox publisher
- [ ] Dispatch worker
- [ ] Rider capacity management
- [ ] Rider offer generation
- [ ] Offer acceptance
- [ ] Offer expiration
- [ ] Dispatch retries
- [ ] Dead-letter queues
- [ ] Offline rider handling
- [ ] Concurrency and race-condition tests

### Phase 5 — Live Tracking and ETA

- [ ] SSE tracking endpoint
- [ ] Initial tracking snapshot
- [ ] Live location updates
- [ ] Order status updates
- [ ] ETA calculation
- [ ] SSE authorization
- [ ] Tracking tests

### Phase 6 — AI Support

- [ ] Spring AI integration
- [ ] Support assistant endpoint
- [ ] Grounded tool calling
- [ ] Customer ownership validation
- [ ] Delay reason classification
- [ ] Operations delay reporting
- [ ] AI fallback handling
- [ ] AI support tests

### Phase 7 — Bonus Features

- [ ] Two-order batching
- [ ] Surge-aware assignment
- [ ] Redis-based rate limiting

### Phase 8 — Testing and Simulator

- [ ] Unit tests
- [ ] Testcontainers integration tests
- [ ] Concurrent dispatch tests
- [ ] Concurrent payment tests
- [ ] Rider movement simulator
- [ ] 200-order and 100-rider simulation
- [ ] 300 orders in two minutes load test
- [ ] Zero double-assignment verification
- [ ] Zero capacity-violation verification
- [ ] Failure recovery tests

### Phase 9 — Deployment and Documentation

- [ ] Application Dockerfile
- [ ] Production configuration
- [ ] Environment variables and secrets
- [ ] GitHub Actions CI/CD
- [ ] Cloud deployment
- [ ] OpenAPI documentation at /docs
- [ ] README documentation
- [ ] Final evaluation contract verification
- [ ] Demo preparation

## 6. Hackathon Requirements

### Mandatory Requirements

- [ ] M1 — Authentication, roles and validation
- [ ] M2 — Order lifecycle and idempotency
- [ ] M3 — Rider location and online presence
- [ ] M4 — Asynchronous concurrency-safe dispatch
- [ ] M5 — Live tracking and ETA
- [ ] M6 — Secure and idempotent payment webhooks
- [ ] M7 — Grounded AI support and delay classification

### Good-to-Have Requirements

- [ ] G1 — Dispatch race-condition integration tests
- [ ] G2 — Simulator with 200 orders and 100 moving riders

### Bonus Requirements

- [ ] Two-order batching
- [ ] Surge-aware assignment
- [ ] Rate limiting

## 7. Required API Contracts

- POST /api/orders
- POST /api/orders/{id}/status
- GET /api/orders/{id}
- GET /api/orders/{id}/track
- POST /api/riders/{id}/location
- GET /api/riders/{id}/offers
- POST /api/riders/{id}/offers/{offerId}/accept
- POST /api/payments/webhook
- POST /api/support/ask
- POST /api/eval/actors
- GET /docs

## 8. Architecture Decisions

- Java 17 instead of Java 21.
- Modular monolith instead of microservices.
- PostgreSQL as the authoritative business database.
- Redis GEO for efficient rider location searches.
- RabbitMQ for asynchronous dispatch.
- Transactional outbox for reliable event publishing.
- Flyway for version-controlled database migrations.
- Hibernate ddl-auto set to validate.
- SSE for live order tracking.
- Database transactions and constraints for assignment safety.
- Payment signature verification using HMAC-SHA256.
- Evaluation endpoints controlled by an environment flag.
- Production secrets supplied through environment variables.

## 9. Known Issues and Pending Verification

- PostgreSQL host port 5432 was unavailable.
  Resolved by changing the host port to 5433.
- Non-blocking Netty TCP keepalive warnings on Windows.
- Spring AI and Springdoc versions require compatibility checks.
- Testcontainers dependencies require configuration.
- No business logic has been implemented yet.
- No automated business or load tests have been executed yet.

## 10. Last Verified Checkpoint

- Initial Maven compilation: BUILD SUCCESS
- PostgreSQL container: Healthy
- Redis container: Healthy
- RabbitMQ container: Healthy
- Spring Boot application: Started
- GET /actuator/health: UP
- Package structure: Completed

## 11. Development Rules

- Implement one phase at a time.
- Preserve previously working business requirements.
- Verify exact evaluation API contracts.
- Test before marking any requirement completed.
- Update this document after each completed phase.
- Create Git commits at verified checkpoints.
- Never commit production secrets.
- Do not introduce unnecessary dependencies.
- Record architecture changes and known limitations.

## 12. Current Task

Phase 0 — Project Initialization: Completed.

Next:
Phase 1.1 — PostgreSQL database schema using Flyway migrations.
