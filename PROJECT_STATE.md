# Tomato Live — Backend Project State

## 1. Project Overview

Project Name: Tomato Live — Order Dispatch and Live Tracking Backend

Project Type: Hackathon Backend Application

Architecture: Modular Monolith

Primary Language: Java 17

Development Approach:
- Requirement-driven implementation.
- Phase-by-phase development.
- Production-oriented architecture.
- Asynchronous order dispatch.
- Database-enforced data integrity.
- Secure authentication and authorization.
- Continuous testing and verification.
- Git checkpoints after major milestones.

Primary Objective:

Build a scalable, reliable and secure food delivery backend
that handles order management, payment verification, rider
assignment, real-time location tracking, delivery ETA and
AI-powered customer support.

The system should support approximately 50,000 orders per day
within a city.

---

## 2. Technology Stack

| Component | Technology |
|-----------|------------|
| Programming Language | Java 17 |
| Backend Framework | Spring Boot 4.1.4 |
| API Framework | Spring Web MVC |
| Authentication | Spring Security |
| Authorization | JWT and RBAC |
| Password Hashing | BCrypt |
| ORM | Spring Data JPA / Hibernate |
| Primary Database | PostgreSQL 17 |
| Database Migration | Flyway |
| Location Storage | Redis GEO |
| Message Broker | RabbitMQ |
| Real-time Tracking | Server-Sent Events (SSE) |
| AI Integration | Spring AI (Planned) |
| API Documentation | OpenAPI / Swagger (Planned) |
| Build Tool | Maven |
| Containerization | Docker |
| Local Infrastructure | Docker Compose |
| Version Control | Git and GitHub |
| API Testing | Postman |
| Automated Testing | JUnit / Spring Boot Test |
| Integration Testing | Testcontainers (Planned) |
| Monitoring | Spring Boot Actuator |

Spring AI, OpenAPI and Testcontainers dependencies will be
introduced only after verifying compatibility with the
existing Java and Spring Boot versions.

---

## 3. GitHub Repository

Repository Name:

tomato-live-backend

Repository URL:

https://github.com/sanjupeddaboina/tomato-live-backend

Branch:

main

Repository Visibility:

Public

Git checkpoint rules:

- Commit only stable implementations.
- Never commit passwords, JWT signing keys or production secrets.
- Review staged files before committing.
- Update PROJECT_STATE.md after major milestones.
- Push verified changes to GitHub.
- Do not rewrite existing Git history unnecessarily.

---

## 4. Mandatory Requirements

### M1 — Authentication and Authorization

- [x] Customer role
- [x] Restaurant role
- [x] Rider role
- [x] Admin role
- [x] JWT authentication implementation
- [x] Role-based authorization foundation
- [x] BCrypt password hashing
- [x] Request validation
- [x] Consistent error response structure
- [x] Customer registration and login
- [x] Restaurant registration and login
- [x] Rider registration and login
- [x] Public admin registration restriction implemented
- [ ] Evaluation actor provisioning
- [ ] Complete endpoint-level authorization verification
- [ ] Complete resource ownership verification
- [ ] Automated authentication and authorization tests

Status: IMPLEMENTED FOUNDATION — VERIFICATION IN PROGRESS

### M2 — Order Management

- [ ] Order creation
- [ ] Idempotency-Key header support
- [ ] Duplicate order prevention
- [ ] Request payload fingerprinting
- [ ] Order item management
- [ ] Order total calculation
- [ ] Order status management
- [ ] Legal state transition enforcement
- [ ] Order cancellation
- [ ] Order details API
- [ ] Order ownership validation
- [ ] Order event history
- [ ] Concurrent order update protection

Status: PENDING

### M3 — Rider Location Management

- [ ] Rider location update API
- [ ] Redis GEO integration
- [ ] Efficient location writes
- [ ] Rider last-seen timestamp tracking
- [ ] Location updates approximately every 5 seconds
- [ ] Rider online/offline detection
- [ ] Offline detection after 60 seconds
- [ ] Nearest rider lookup
- [ ] Stale rider exclusion
- [ ] Location ownership validation
- [ ] Atomic location and last-seen updates

Status: PENDING

### M4 — Asynchronous Rider Dispatch

- [ ] RabbitMQ exchange configuration
- [ ] Dispatch queue configuration
- [ ] Asynchronous dispatch worker
- [ ] Transactional outbox
- [ ] Nearest available rider selection
- [ ] Configurable search radius
- [ ] Rider capacity enforcement
- [ ] Rider offer creation
- [ ] Offer acceptance API
- [ ] Offer listing API
- [ ] 30-second offer expiration
- [ ] Automatic offer reassignment
- [ ] Late acceptance rejection
- [ ] Duplicate assignment prevention
- [ ] Concurrent acceptance protection
- [ ] Idempotent message processing
- [ ] Retry and dead-letter handling
- [ ] Recovery of expired or interrupted dispatch operations

Status: PENDING

### M5 — Real-Time Tracking and ETA

- [ ] SSE tracking endpoint
- [ ] Initial tracking snapshot
- [ ] Order status events
- [ ] Rider location events
- [ ] Estimated delivery time calculation
- [ ] ETA updates during delivery
- [ ] SSE heartbeat
- [ ] Connection cleanup
- [ ] Tracking authorization
- [ ] Tracking resource ownership validation

Status: PENDING

### M6 — Payment Webhook

- [ ] Payment webhook endpoint
- [ ] Raw request body signature verification
- [ ] HMAC-SHA256 signature validation
- [ ] Constant-time signature comparison
- [ ] Timestamp validation
- [ ] Replay protection
- [ ] Payment event idempotency
- [ ] Payment amount verification
- [ ] Payment event persistence
- [ ] Payment status management
- [ ] Prevent order acceptance before successful payment
- [ ] Concurrent payment event protection
- [ ] Cancelled order payment handling

Status: PENDING

### M7 — AI-Powered Customer Support

- [ ] Customer support endpoint
- [ ] Spring AI integration
- [ ] Read-only backend tool calling
- [ ] Order status retrieval
- [ ] Order timeline retrieval
- [ ] Delay reason classification
- [ ] Customer ownership enforcement
- [ ] Grounded AI responses
- [ ] Deterministic fallback responses
- [ ] Operations delay classification

Status: PENDING

---

## 5. Good-to-Have Requirements

### G1 — Automated Integration Tests

- [ ] Concurrent rider acceptance tests
- [ ] Duplicate assignment prevention tests
- [ ] Rider capacity concurrency tests
- [ ] Offer expiration tests
- [ ] Late acceptance tests
- [ ] Payment signature tests
- [ ] Payment replay tests
- [ ] Order idempotency tests
- [ ] Authentication and authorization tests
- [ ] Transaction rollback tests
- [ ] Message redelivery tests
- [ ] Dispatch recovery tests

Status: PENDING

### G2 — Load Simulation

- [ ] Simulator for 200 orders
- [ ] Simulator for 100 moving riders
- [ ] Concurrent location updates
- [ ] Concurrent order creation
- [ ] Automated offer acceptance
- [ ] Delivery lifecycle simulation
- [ ] Dispatch latency measurement
- [ ] Capacity violation detection
- [ ] Duplicate assignment detection
- [ ] Simulation result reporting

Status: PENDING

---

## 6. Bonus Requirements

### B1 — Order Batching

- [ ] Assign compatible orders to the same rider
- [ ] Maximum two orders per batch
- [ ] Nearby pickup and drop-off evaluation
- [ ] Rider capacity validation
- [ ] Delivery deadline consideration
- [ ] Avoid excessive delivery delays

### B2 — Surge-Aware Assignment

- [ ] Identify high-demand delivery zones
- [ ] Identify rider availability by zone
- [ ] Prioritize long-waiting orders
- [ ] Demand-aware dispatch scheduling
- [ ] Preserve nearest eligible rider selection

### B3 — Rate Limiting

- [ ] Redis-based rate limiting
- [ ] Atomic token bucket or equivalent implementation
- [ ] Authentication endpoint protection
- [ ] Rider location endpoint protection
- [ ] Order creation endpoint protection
- [ ] AI support endpoint protection
- [ ] Consistent HTTP 429 responses

All bonus requirements are currently PENDING.

---

## 7. Architecture Decisions

### 7.1 Modular Monolith

The application will remain a single deployable backend.

Modules will have clear responsibilities and boundaries.

Microservices will not be introduced unnecessarily during
the hackathon.

### 7.2 PostgreSQL as Source of Truth

PostgreSQL stores durable business data:

- Users
- Restaurants
- Riders
- Orders
- Order items
- Order events
- Rider offers
- Payment events
- Transactional outbox events

Critical business invariants must be enforced using database
constraints, transactions and appropriate locking.

### 7.3 Redis for Real-Time Data

Redis will store frequently changing operational data:

- Rider coordinates
- Rider last-seen timestamps
- Geospatial indexes
- Rate limiting counters

Redis must not be the sole source of truth for durable order
assignments or rider capacity.

### 7.4 RabbitMQ for Asynchronous Dispatch

Order dispatch must never execute directly inside the order
HTTP request.

Planned flow:

1. Restaurant marks an order READY.
2. Order status and outbox event are persisted transactionally.
3. Outbox publisher sends the dispatch event to RabbitMQ.
4. Dispatch worker consumes the event.
5. Eligible nearby riders are identified.
6. A rider offer is created.
7. Rider accepts the offer or the offer expires.
8. Expired offers trigger another dispatch attempt.

RabbitMQ consumers must tolerate duplicate message delivery.

### 7.5 Transactional Outbox

The transactional outbox will prevent inconsistent states
between PostgreSQL commits and RabbitMQ publication.

Publisher confirms, retries and idempotent consumers will
be implemented.

### 7.6 Real-Time Tracking

Server-Sent Events will be used for customer order tracking.

SSE is selected because the primary tracking communication
is server-to-client.

The initial implementation will support a single application
instance.

Multi-instance event distribution is a future scaling concern.

---

## 8. Project Package Structure

Base package:

com.tomato.live

Current and planned structure:

src/main/java/com/tomato/live/
|
|-- TomatoLiveApplication.java
|
|-- common/
|   |-- config/
|   |-- dto/
|   |   |-- ErrorResponse.java
|   |-- exception/
|       |-- BusinessException.java
|       |-- ConflictException.java
|       |-- ForbiddenException.java
|       |-- ResourceNotFoundException.java
|       |-- GlobalExceptionHandler.java
|
|-- auth/
|   |-- controller/
|   |   |-- AuthController.java
|   |-- dto/
|   |   |-- RegisterRequest.java
|   |   |-- LoginRequest.java
|   |   |-- AuthResponse.java
|   |-- service/
|   |   |-- AuthService.java
|   |-- security/
|       |-- SecurityConfig.java
|       |-- JwtProperties.java
|       |-- JwtService.java
|       |-- JwtRoleConverter.java
|       |-- JwtAuthenticationEntryPoint.java
|       |-- JwtAccessDeniedHandler.java
|       |-- AuthenticatedActor.java
|       |-- AuthenticatedActorProvider.java
|
|-- actor/
|   |-- entity/
|   |   |-- User.java
|   |   |-- Restaurant.java
|   |   |-- Rider.java
|   |-- enums/
|   |   |-- Role.java
|   |-- repository/
|   |   |-- UserRepository.java
|   |   |-- RestaurantRepository.java
|   |   |-- RiderRepository.java
|   |-- controller/
|   |-- service/
|   |-- dto/
|
|-- order/
|   |-- controller/
|   |-- service/
|   |-- repository/
|   |-- entity/
|   |-- dto/
|
|-- payment/
|-- location/
|-- dispatch/
|-- tracking/
|-- support/
|-- outbox/
|-- eval/

Resources:

src/main/resources/
|-- application.yml
|-- db/
|-- migration/
|-- V1__create_actor_tables.sql
|-- V2__add_user_phone_number.sql

Tests:

src/test/java/com/tomato/live/
|-- TomatoLiveApplicationTests.java

Project root:

|-- pom.xml
|-- compose.yaml
|-- .gitignore
|-- PROJECT_STATE.md
|-- Maven wrapper files

Note:

Empty planned packages may not yet appear in Git because
Git does not track empty directories.

---

## 9. Local Development Environment

Operating System: Windows 11

Java Version: 17.0.12

Maven Version: 3.9.12

IDE: IntelliJ IDEA

Docker Desktop: Installed

Docker Compose: Installed

WSL2: Available

Git: Installed

### Local Infrastructure

| Service | Container | Host Port |
|---------|-----------|-----------|
| PostgreSQL | tomato-postgres | 5433 |
| Redis | tomato-redis | 6379 |
| RabbitMQ | tomato-rabbitmq | 5672 |
| RabbitMQ Management | tomato-rabbitmq | 15672 |
| Spring Boot | Local application | 8080 |

PostgreSQL container port: 5432

PostgreSQL host port: 5433

Host port 5433 is intentionally used because port 5432
encountered a Windows port binding restriction.

Database Name:

tomato_live

Database User:

tomato

Infrastructure startup:

docker compose up -d

Infrastructure verification:

docker compose ps

Database access:

docker exec -it tomato-postgres psql -U tomato -d tomato_live

RabbitMQ Management:

http://localhost:15672

Application Health:

http://localhost:8080/actuator/health

---

## 10. Environment Configuration

Supported environment variables:

- DB_URL
- DB_USERNAME
- DB_PASSWORD
- REDIS_HOST
- REDIS_PORT
- RABBITMQ_HOST
- RABBITMQ_PORT
- RABBITMQ_USERNAME
- RABBITMQ_PASSWORD
- SERVER_PORT
- JWT_SECRET
- EVAL_ENABLED

Planned environment variables:

- PAYMENT_WEBHOOK_SECRET
- AI provider configuration and credentials

JWT_SECRET requirements:

- Must be valid Base64.
- Must decode to at least 32 bytes.
- Must not be committed to Git.
- Must be supplied to the runtime application.

Evaluation feature flag:

EVAL_ENABLED=false by default.

Production secrets must be provided using environment
variables or an appropriate secret management mechanism.

Local development credentials must never be reused in
production.

---

## 11. Database Configuration

Database: PostgreSQL

Schema Management: Flyway

Hibernate configuration:

ddl-auto: validate

Important rules:

- Flyway manages database schema changes.
- Hibernate validates entity mappings.
- Do not use Hibernate ddl-auto update in production.
- Never modify an already applied migration.
- Introduce a new versioned migration for schema changes.
- Preserve database constraints.
- Store timestamps consistently using UTC.

### Applied Migrations

V1__create_actor_tables.sql

- Creates users table.
- Creates restaurants table.
- Creates riders table.
- Adds primary keys and foreign keys.
- Adds role validation.
- Adds unique email constraint.
- Adds rider capacity constraints.
- Adds restaurant coordinate constraints.

Status: APPLIED AND VERIFIED

V2__add_user_phone_number.sql

- Adds phone_number to users.
- Enforces mandatory phone number.
- Enforces unique phone number.
- Enforces Indian mobile number format.

Status: APPLIED AND VERIFIED

Current verified Flyway schema version: 2

---

## 12. Current Database Schema

### users

Fields:

- id: UUID, primary key
- name: VARCHAR(100), not null
- email: VARCHAR(255), not null, unique
- phone_number: VARCHAR(15), not null, unique
- password_hash: VARCHAR(255), not null
- role: VARCHAR(20), not null
- created_at: TIMESTAMPTZ
- updated_at: TIMESTAMPTZ

Constraints:

- Name cannot be blank.
- Email must be normalized.
- Email must be unique.
- Phone number must be unique.
- Phone number must match the Indian mobile number format.
- Role must be CUSTOMER, RESTAURANT, RIDER or ADMIN.

### restaurants

Fields:

- id: UUID, primary key
- user_id: UUID, unique foreign key
- name: VARCHAR(150), not null
- latitude: DOUBLE PRECISION
- longitude: DOUBLE PRECISION
- created_at: TIMESTAMPTZ
- updated_at: TIMESTAMPTZ

Constraints:

- One restaurant profile per associated user.
- Restaurant name cannot be blank.
- Coordinates must be geographically valid.
- Registration coordinates must also support Redis GEO.

### riders

Fields:

- id: UUID, primary key
- user_id: UUID, unique foreign key
- capacity: INTEGER, default 2
- active_load: INTEGER, default 0
- created_at: TIMESTAMPTZ
- updated_at: TIMESTAMPTZ

Constraints:

- One rider profile per associated user.
- Capacity must be greater than zero.
- Active load cannot be negative.
- Active load cannot exceed capacity.

Future tables will be introduced through new Flyway
migrations during their respective implementation phases.

---

## 13. Authentication and Authorization

### Roles

CUSTOMER

- Create orders.
- View own orders.
- Track own orders.
- Cancel orders when permitted.
- Access customer support for own orders.

RESTAURANT

- Manage orders belonging to the restaurant.
- Accept eligible paid orders.
- Mark orders READY.
- Cancel orders when permitted.

RIDER

- Update own location.
- View own active offers.
- Accept valid offers.
- Update assigned delivery lifecycle.

ADMIN

- Access authorized operational functionality.
- Perform permitted administrative operations.
- Public admin registration is forbidden.

Role-specific order, rider and support permissions are
planned and must be implemented with their respective APIs.

### JWT Configuration

Algorithm: HS256

Issuer: tomato-live

Expiration: 3600 seconds

Authentication Type: Bearer Token

Session Policy: STATELESS

Password Encoder: BCrypt

BCrypt Strength: 12

JWT Claims:

- sub
- actor_id
- role
- iss
- iat
- exp
- jti

JWT validation includes:

- Signature verification.
- Issuer verification.
- Expiration validation.
- Required claim validation.
- UUID format validation.
- Supported role validation.
- Customer/admin actor identity consistency.
- Issued-at and expiration consistency.

### Actor Identity Rules

CUSTOMER:

actorId = userId

ADMIN:

actorId = userId

RESTAURANT:

actorId = restaurant profile ID

RIDER:

actorId = rider profile ID

AuthenticatedActorProvider provides authenticated user ID,
actor ID and role.

Resource ownership must be checked using authenticated
identity rather than trusting IDs supplied by clients.

---

## 14. Implemented Authentication Business Rules

- Customer registration is supported.
- Restaurant registration is supported.
- Rider registration is supported.
- Public admin registration is forbidden.
- Email addresses are normalized.
- Duplicate email registration is rejected.
- Duplicate phone number registration is rejected.
- Passwords are hashed using BCrypt.
- Passwords are never returned in API responses.
- Passwords exceeding the BCrypt byte limit are rejected.
- Restaurant name is mandatory for restaurant registration.
- Restaurant latitude and longitude are mandatory.
- Restaurant coordinates must support Redis GEO.
- Rider default capacity is 2.
- Rider initial active load is 0.
- User and actor profile creation are transactional.
- Invalid login credentials return HTTP 401.
- JWT tokens contain authenticated actor identity.
- Database unique constraints protect against concurrent
  duplicate account creation.

Concurrent duplicate registration behavior still requires
automated verification.

---

## 15. API Contract

### Implemented Authentication APIs

POST /api/auth/register

POST /api/auth/login

Authentication response fields:

- token
- tokenType
- expiresIn
- userId
- actorId
- role

Registration success: HTTP 201

Login success: HTTP 200

### Required Order APIs

POST /api/orders

Required header:

Idempotency-Key

POST /api/orders/{id}/status

GET /api/orders/{id}

GET /api/orders/{id}/track

Tracking mechanism: SSE

### Required Rider APIs

POST /api/riders/{id}/location

GET /api/riders/{id}/offers

POST /api/riders/{id}/offers/{offerId}/accept

### Required Payment API

POST /api/payments/webhook

### Required AI Support API

POST /api/support/ask

### Required Evaluation API

POST /api/eval/actors

### API Documentation

/docs

OpenAPI documentation must be accessible as required by
the evaluation specification.

### Monitoring APIs

GET /actuator/health

GET /actuator/metrics

GET /actuator/info

Health endpoint is public.

Other currently exposed management endpoints require
authentication.

Production management endpoint access must be reviewed
and restricted appropriately.

---

## 16. Exact Evaluation Contracts

These contracts must be preserved.

Do not rename endpoints or required JSON fields.

### Evaluation Actor Provisioning

POST /api/eval/actors

Request:

{
"riders": 100,
"restaurants": 10,
"customers": 100,
"near": {
"lat": 17.4483,
"lng": 78.3915
},
"rider_capacity": 2
}

Response structure:

{
"riders": [
{
"id": "<rider-profile-uuid>",
"token": "<jwt>",
"capacity": 2
}
],
"restaurants": [
{
"id": "<restaurant-profile-uuid>",
"token": "<jwt>"
}
],
"customers": [
{
"id": "<customer-user-uuid>",
"token": "<jwt>"
}
]
}

Requirements:

- Controlled by EVAL_ENABLED.
- Disabled by default.
- Return correct actor IDs.
- Return valid JWT tokens.
- Preserve requested rider capacity.
- Generate unique actor identities.
- Preserve all database constraints.
- Use synthetic account information.
- Generate locations near the requested coordinates.
- Avoid exposing passwords or signing secrets.

Status: PENDING

### Rider Offer Listing

GET /api/riders/{id}/offers

Response structure:

{
"offers": [
{
"offer_id": "<offer-uuid>",
"order_id": "<order-uuid>"
}
]
}

Expired, cancelled or accepted offers must not appear as
active pending offers.

Status: PENDING

### Payment Webhook

POST /api/payments/webhook

Request structure:

{
"id": "<payment-event-id>",
"type": "payment.succeeded",
"data": {
"order_id": "<order-uuid>",
"amount": 100
}
}

Required header:

X-Signature: t=<unix-seconds>,v1=<hex-hmac>

Signature input:

<timestamp>.<raw-request-body>

Signature algorithm:

HMAC-SHA256

The evaluator-provided webhook secret must be supplied
through deployment configuration.

Do not hardcode the webhook secret into Java source code.

Status: PENDING

### Order Response

Required order response fields include:

- id
- status
- total

Additional fields may be included only when compatible
with the evaluation contract.

---

## 17. Order Lifecycle

Planned order statuses:

- PLACED
- ACCEPTED
- READY
- PICKED_UP
- DELIVERED
- CANCELLED

Normal lifecycle:

PLACED
-> ACCEPTED
-> READY
-> PICKED_UP
-> DELIVERED

Business rules:

- Orders must follow legal state transitions.
- Orders cannot be accepted before successful payment.
- READY orders trigger asynchronous rider dispatch.
- Only an appropriately assigned rider can pick up an order.
- Only picked-up orders can be delivered.
- Delivered orders cannot be modified arbitrarily.
- Cancelled orders cannot return to active states.
- Cancellation after pickup is forbidden in the initial design.
- Cancellation must release any associated reserved capacity.
- Every meaningful status transition must be recorded.

Planned cancellation permissions:

- CUSTOMER: Own PLACED or ACCEPTED orders.
- RESTAURANT: Own PLACED or ACCEPTED orders.
- ADMIN: Permitted pre-pickup cancellation, including READY.

These detailed cancellation permissions are design decisions
and must be checked against the evaluation requirements
before implementation.

Payment acceptance design:

Payment verification and restaurant acceptance should remain
distinct operations unless the evaluation contract explicitly
requires automatic order acceptance after payment.

This behavior must be finalized before Phase 2 implementation.

---

## 18. Order Idempotency

Order creation must support the Idempotency-Key header.

Planned behavior:

- Scope idempotency keys to the authenticated customer.
- Persist the key with the order.
- Persist a normalized request fingerprint.
- Same key and same payload return the existing order.
- Same key and different payload return HTTP 422.
- Concurrent requests must not create duplicate orders.
- Database uniqueness provides final enforcement.

Planned database constraint:

UNIQUE(customer_id, idempotency_key)

Order totals must be calculated by the backend using order
items rather than accepting an arbitrary client total.

The initial design uses submitted item prices because a
trusted menu catalog is not yet part of the implemented scope.

A production system would require server-controlled pricing.

---

## 19. Rider Location Design

Redis GEO will store rider coordinates.

A Redis sorted set will track rider last-seen timestamps.

Location update rules:

- Rider can update only their own location.
- Coordinates must be finite and within supported bounds.
- Redis GEO latitude limits must be respected.
- Location and last-seen updates should be atomic.
- Riders send updates approximately every 5 seconds.
- Riders become offline after 60 seconds without updates.
- Offline riders must not receive new offers.
- Stale riders must be excluded during dispatch selection.

A scheduled cleanup process will remove stale geospatial
entries safely.

Location cleanup must not remove a rider who has recently
submitted a fresh location update.

---

## 20. Rider Dispatch Design

Default search radius: 5 km

Default offer timeout: 30 seconds

Default rider offline timeout: 60 seconds

Default dispatch retry delay: 5 seconds

### Dispatch Flow

1. Consume READY order event.
2. Verify that the order remains eligible for dispatch.
3. Verify that no active assignment exists.
4. Find nearby riders using Redis GEO.
5. Exclude stale or offline riders.
6. Exclude riders without available capacity.
7. Exclude riders already attempted in the current round.
8. Select the nearest eligible rider.
9. Reserve capacity atomically.
10. Create a pending rider offer.
11. Wait for acceptance or expiration.
12. Reassign when an offer expires.

### Concurrency Rules

- One order cannot have two active rider assignments.
- One order cannot have multiple active pending offers.
- Rider active load cannot exceed rider capacity.
- Capacity reservation must be atomic.
- Capacity release must be idempotent.
- Order assignment must be transactional.
- Offer acceptance must validate ownership.
- Offer acceptance must validate expiration.
- Late acceptance must return an appropriate conflict response.
- Duplicate acceptance must not reserve capacity twice.
- Duplicate messages must not create duplicate offers.

### Planned Database Protection

- Row-level locking.
- Conditional atomic rider capacity updates.
- Partial unique index for pending offers.
- Consistent lock acquisition order.
- Transactional order and offer updates.
- Database-authoritative offer expiration checks.

Planned capacity update condition:

active_load < capacity

### Offer Statuses

- PENDING
- ACCEPTED
- EXPIRED
- CANCELLED

### Recovery Rules

- Expired offers release reserved capacity.
- Expired offers trigger another dispatch attempt.
- Cancelled orders release reserved capacity.
- Delivered orders release assigned capacity.
- Offline riders with pending offers should be excluded
  or have their offers cancelled safely.
- Offline assigned riders before pickup may require
  controlled reassignment after an appropriate grace period.
- Orders already picked up must not be automatically
  reassigned without a safe operational workflow.

### RabbitMQ Reliability

- Publisher confirms.
- Durable queues.
- Persistent messages.
- Manual consumer acknowledgements.
- Retry handling.
- Dead-letter queues.
- Idempotent message consumers.
- Scheduled recovery of interrupted dispatch operations.

All dispatch functionality remains planned.

---

## 21. Real-Time Tracking and ETA

Tracking endpoint:

GET /api/orders/{id}/track

Planned SSE events:

- Initial order snapshot
- Order status update
- Rider location update
- ETA update
- Heartbeat

Planned heartbeat interval: 15 seconds

Tracking authorization:

- Customer can track only their own order.
- Other roles require explicitly authorized access.
- Unrelated users must not access tracking information.

Initial ETA estimation assumptions:

- Straight-line distance adjusted by a road factor of 1.3.
- Average rider speed of 20 km/h.
- Estimated preparation time of 15 minutes.

These values are configurable design assumptions, not
verified real-world travel predictions.

Before pickup:

ETA considers preparation, rider arrival and delivery travel.

After pickup:

ETA considers remaining rider-to-destination travel.

ETA must never be presented as a guaranteed delivery time.

---

## 22. Payment Security

Payment webhook verification must use the original raw
request body.

Planned verification sequence:

1. Read raw request body.
2. Parse X-Signature header.
3. Validate timestamp.
4. Calculate HMAC-SHA256.
5. Compare signatures in constant time.
6. Validate payment event structure.
7. Validate order and amount.
8. Persist payment event idempotently.
9. Update payment state transactionally.
10. Prevent duplicate business side effects.

Planned timestamp tolerance: 300 seconds

Required protection:

- Forged signatures.
- Malformed signatures.
- Stale timestamps.
- Excessively future-dated timestamps.
- Duplicate event IDs.
- Concurrent duplicate events.
- Multiple success events for the same order.
- Incorrect payment amounts.
- Payment events for cancelled orders.

Duplicate event handling must distinguish harmless webhook
retries from malicious replay attempts while satisfying the
evaluator's expected response behavior.

Cancelled order payments may require a refund-required flag.

Actual refund processing is outside the current implemented
scope.

---

## 23. AI Customer Support Design

Endpoint:

POST /api/support/ask

Supported customer questions include:

- Where is my order?
- Why is my order late?
- What is my order status?
- When will my order arrive?

Planned read-only tools:

- listMyOrders
- getOrder
- getOrderTimeline
- getDelayReason

AI security rules:

- Use authenticated customer identity.
- Never trust a customer ID generated by the AI model.
- Never expose another customer's order.
- Never expose passwords or authentication tokens.
- Do not allow AI tools to modify orders.
- Do not fabricate order status or delivery information.
- Retrieve business facts from the backend.
- Provide deterministic fallback when AI is unavailable.

Planned delay classifications:

- ON_TIME
- PAYMENT_DELAY
- KITCHEN_DELAY
- NO_RIDER_AVAILABLE
- OFFERS_TIMED_OUT
- RIDER_DELAY

Delay classification should be determined from actual
backend state and order events.

---

## 24. Error Handling

Implemented error response fields:

- timestamp
- status
- error
- code
- message
- path
- validationErrors (when applicable)

Implemented exception classes:

- ResourceNotFoundException
- BusinessException
- ConflictException
- ForbiddenException

Implemented global exception handling includes:

- Resource not found.
- Business rule violations.
- Resource conflicts.
- Forbidden operations.
- Request field validation.
- Constraint validation.
- Invalid JSON request body.
- Invalid request parameter type.
- Invalid login credentials.
- Missing authentication credentials.
- Database integrity violations.

JWT authentication failures are handled by:

JwtAuthenticationEntryPoint

Authorization failures in the security filter chain are
handled by:

JwtAccessDeniedHandler

### HTTP Status Conventions

| Status | Purpose |
|--------|---------|
| 200 | Successful operation |
| 201 | Resource created |
| 400 | Invalid request or business rule violation |
| 401 | Missing or invalid authentication |
| 403 | Forbidden operation |
| 404 | Resource not found |
| 409 | Resource or concurrency conflict |
| 422 | Idempotency payload mismatch (planned) |
| 429 | Rate limit exceeded (planned) |
| 500 | Unexpected internal failure |

Raw SQL errors, stack traces and sensitive information
must never be exposed to API clients.

Unexpected database integrity failures currently receive
a generic internal error response.

Internal diagnostic logging and consistent handling of
additional feature-specific exceptions must be completed
as required.

---

## 25. Development Roadmap

### Phase 0 — Project Initialization

- [x] 0.1 — Development environment verification
- [x] 0.2 — Spring Boot project initialization
- [x] 0.3 — Docker Compose infrastructure
- [x] 0.4 — Maven dependency configuration
- [x] 0.5 — Application configuration
- [x] 0.6 — Modular package structure
- [x] 0.7 — GitHub repository and project state tracking

Status: COMPLETED

### Phase 1 — Authentication and Actor Management

- [x] 1.1 — Flyway actor database migrations
- [x] 1.2 — Role enumeration
- [x] 1.3 — Actor JPA entities
- [x] 1.4 — Actor repositories
- [x] 1.5 — Global exception handling
- [x] 1.6 — Request validation
- [x] 1.7 — JWT authentication
- [x] 1.8 — Role-based authorization implementation
- [x] 1.9 — Authentication and actor registration APIs
- [ ] 1.10 — Evaluation actor provisioning API
- [ ] 1.11 — Automated integration and security testing

Status: IN PROGRESS

#### Phase 1.9 — Detailed Progress

- [x] 1.9.1 — Authentication service
- [x] 1.9.2 — Customer registration
- [x] 1.9.3 — Restaurant registration
- [x] 1.9.4 — Rider registration
- [x] 1.9.5 — Login and JWT generation
- [x] 1.9.6 — Authentication controller
- [x] 1.9.7 — Authentication exception handling
- [ ] 1.9.8 — Complete manual API verification

Implementation is complete.

13 of 18 manual verification checks are explicitly confirmed.

Five remaining checks require confirmation.

#### Phase 1.10 — Evaluation Actor Provisioning

- [ ] 1.10.1 — Evaluation configuration and feature flag
- [ ] 1.10.2 — Evaluation request DTO
- [ ] 1.10.3 — Evaluation response DTOs
- [ ] 1.10.4 — Actor provisioning service
- [ ] 1.10.5 — Evaluation controller
- [ ] 1.10.6 — Security configuration integration
- [ ] 1.10.7 — Build and API testing

### Phase 2 — Order Management and Payments

- [ ] Order database migration
- [ ] Order status enumeration
- [ ] Order entities
- [ ] Order repositories
- [ ] Order request and response DTOs
- [ ] Order creation
- [ ] Order idempotency
- [ ] Order lifecycle management
- [ ] Order cancellation
- [ ] Order event history
- [ ] Payment database migration
- [ ] Payment webhook signature verification
- [ ] Payment idempotency
- [ ] Payment business rules
- [ ] Transactional outbox
- [ ] Order and payment API testing

### Phase 3 — Rider Location Management

- [ ] Redis configuration
- [ ] Location request validation
- [ ] Redis GEO integration
- [ ] Location update service
- [ ] Location controller
- [ ] Last-seen tracking
- [ ] Offline rider detection
- [ ] Nearest rider search
- [ ] Location API testing

### Phase 4 — Asynchronous Dispatch

- [ ] RabbitMQ configuration
- [ ] Dispatch database migration
- [ ] Offer entities and repositories
- [ ] Dispatch event publishing
- [ ] Dispatch worker
- [ ] Rider selection
- [ ] Atomic capacity reservation
- [ ] Offer creation
- [ ] Offer listing
- [ ] Offer acceptance
- [ ] Offer expiration
- [ ] Automatic reassignment
- [ ] Retry and dead-letter handling
- [ ] Recovery mechanisms
- [ ] Dispatch concurrency testing

### Phase 5 — Real-Time Tracking

- [ ] Tracking DTOs
- [ ] SSE connection management
- [ ] Tracking authorization
- [ ] Initial order snapshot
- [ ] Order status events
- [ ] Rider location events
- [ ] ETA calculation
- [ ] Heartbeat and cleanup
- [ ] Tracking API testing

### Phase 6 — AI Customer Support

- [ ] Compatible Spring AI dependency
- [ ] AI provider configuration
- [ ] Support request and response DTOs
- [ ] Read-only order tools
- [ ] Delay classification
- [ ] AI support service
- [ ] Support controller
- [ ] Ownership enforcement
- [ ] Fallback handling
- [ ] AI support testing

### Phase 7 — Bonus Features

- [ ] Order batching
- [ ] Surge-aware dispatch
- [ ] Redis-based rate limiting
- [ ] Bonus feature testing

### Phase 8 — Comprehensive Testing and Simulation

- [ ] Unit tests
- [ ] Integration tests
- [ ] Authentication tests
- [ ] Authorization tests
- [ ] Database constraint tests
- [ ] Concurrent order creation tests
- [ ] Concurrent rider assignment tests
- [ ] Rider capacity tests
- [ ] Payment replay tests
- [ ] Dispatch recovery tests
- [ ] Broker failure tests
- [ ] Simulator implementation
- [ ] Load testing
- [ ] Performance analysis

### Phase 9 — Documentation and Deployment

- [ ] OpenAPI dependency integration
- [ ] Swagger documentation
- [ ] Required /docs endpoint
- [ ] README documentation
- [ ] Production Dockerfile
- [ ] Production configuration
- [ ] Secret management
- [ ] Deployment
- [ ] Public endpoint verification
- [ ] Evaluation contract verification
- [ ] Final load testing
- [ ] Hackathon walkthrough preparation
- [ ] Final GitHub checkpoint

---

## 26. Latest Manual Authentication Test Results

Date: 22 December 2026

| No. | Test | Expected | Status |
|-----|------|----------|--------|
| 1 | Customer registration | 201 | PASSED |
| 2 | Restaurant registration | 201 | PASSED |
| 3 | Rider registration | 201 | PASSED |
| 4 | Customer login | 200 | PASSED |
| 5 | Restaurant login | 200 | PASSED |
| 6 | Rider login | 200 | PASSED |
| 7 | Incorrect password | 401 | PASSED |
| 8 | Duplicate email | 409 | PASSED |
| 9 | Duplicate phone number | 409 | PASSED |
| 10 | Public admin registration | 403 | AWAITING CONFIRMATION |
| 11 | Invalid request validation | 400 | AWAITING CONFIRMATION |
| 12 | Restaurant without location | 400 | PASSED |
| 13 | Valid JWT authentication | 200 | AWAITING CONFIRMATION |
| 14 | Missing JWT rejection | 401 | AWAITING CONFIRMATION |
| 15 | Invalid JWT rejection | 401 | AWAITING CONFIRMATION |
| 16 | Database profile verification | Valid | PASSED |
| 17 | Rider capacity verification | 2 / 0 | PASSED |
| 18 | BCrypt hash format verification | True | PASSED |

Confirmed manual checks: 13/18

Remaining confirmations: 5/18

Earlier JWT foundation tests also confirmed public health
access and rejection of missing and invalid tokens.

The remaining checks above represent verification against
the latest authentication implementation.

---

## 27. Verified Database Results

Users table:

- Test Customer — CUSTOMER
- Test Restaurant Owner — RESTAURANT
- Test Rider — RIDER

Total users: 3

Restaurants table:

- Restaurant name: Tomato Kitchen
- Latitude: 17.4483
- Longitude: 78.3915
- Foreign key relationship: VERIFIED

Total restaurant profiles: 1

Riders table:

- Capacity: 2
- Active load: 0
- Foreign key relationship: VERIFIED

Total rider profiles: 1

Password verification:

- Customer BCrypt hash format: VERIFIED
- Restaurant BCrypt hash format: VERIFIED
- Rider BCrypt hash format: VERIFIED

No unexpected duplicate accounts were observed.

These are synthetic local development records.

---

## 28. Latest Build Verification

Command:

mvn clean verify

Result:

BUILD SUCCESS

Verified after introducing the test-only JWT configuration.

The existing contextLoads test passed without requiring
manual JWT environment configuration in the Maven terminal.

This verifies application context initialization.

It does not establish complete functional, concurrency,
security or load test coverage.

---

## 29. Resolved Issues

### Issue 1 — PostgreSQL Port Conflict

Problem:

Docker could not bind PostgreSQL to host port 5432.

Resolution:

Changed the host port to 5433 while retaining PostgreSQL
container port 5432.

Status: RESOLVED

### Issue 2 — IntelliJ Maven Configuration

Problem:

IDE dependency resolution and Java SDK configuration issues.

Resolution:

Configured Maven installation and Java 17 consistently
for the project, Maven runner and Maven importer.

Status: RESOLVED

### Issue 3 — JWT Runtime Environment Variable

Problem:

Spring Boot could not initialize the JWT signing key when
JWT_SECRET was missing from the runtime environment.

Resolution:

Configured a valid Base64-encoded signing key in the
application runtime configuration.

Status: RESOLVED FOR VERIFIED LOCAL STARTUP

The runtime application still requires a configured secret.

### Issue 4 — Recurring Maven JWT Test Failure

Problem:

mvn clean verify failed because the context-loading test
depended on the runtime JWT_SECRET environment variable.

Resolution:

Updated TomatoLiveApplicationTests.java using:

- SecureRandom
- A generated 32-byte test signing key
- Base64 encoding
- DynamicPropertySource

The test signing key is isolated from runtime configuration.

No production security configuration was weakened.

Status: RESOLVED AND BUILD VERIFIED

### Issue 5 — Initial Registration HTTP 401

Problem:

The registration request initially returned HTTP 401.

Resolution:

Verified the Postman request configuration and successfully
registered the customer.

No Java security configuration changes were required.

The precise initial request mistake was not independently
established.

Status: REGISTRATION SUCCESSFULLY VERIFIED

---

## 30. Pending Technical Verification

- Confirm the five remaining manual authentication checks.
- Concurrent duplicate account registration.
- JWT signature tampering rejection.
- JWT expiration rejection.
- JWT required claim validation tests.
- Role-based endpoint authorization.
- Resource ownership enforcement.
- Authentication timing and rate limiting protection.
- Reusable integration test configuration.
- Test infrastructure isolation.
- Internal diagnostic logging.
- Production management endpoint restrictions.
- Feature-specific exception handling.
- Spring AI dependency compatibility.
- OpenAPI dependency compatibility.
- Testcontainers dependency compatibility.
- Evaluation actor provisioning contract.
- Full order, payment and dispatch implementation.
- Full simulator and load testing.
- Production deployment.

No unimplemented or untested requirement should be marked
as fully completed.

---

## 31. Evaluation and Performance Targets

Required evaluation scenario:

- Approximately 100 riders.
- Approximately 300 orders within 2 minutes.
- No double rider assignment.
- No rider capacity violations.
- Correct rejection of forged payment webhooks.
- Correct replay protection.
- Functional required API endpoints.
- Publicly accessible deployed backend.
- Accessible API documentation.

Internal engineering targets:

- Zero duplicate order assignments.
- Zero rider capacity violations.
- First offer p95 latency target: within 2 seconds
  under the agreed test workload.
- Offer expiration: 30 seconds.
- Rider offline detection: approximately 60 seconds.
- All mandatory requirements implemented and verified.
- Good-to-have and bonus requirements implemented where
  feasible within the hackathon schedule.

These are targets, not measured achievements.

Load simulations must include completed deliveries that
release rider capacity.

For example, 100 riders with capacity 2 cannot handle
300 simultaneously active assignments without capacity
being released.

Actual performance must be measured before making
scalability claims.

---

## 32. Development Rules

1. Read PROJECT_STATE.md before continuing development.

2. Preserve all mandatory, good-to-have and bonus
   requirements.

3. Follow the agreed phase-by-phase roadmap.

4. Implement one file or closely related logical unit
   at a time.

5. Provide exact file paths and complete code when
   replacing existing files.

6. Do not overwrite working implementations unnecessarily.

7. Inspect existing code before modifying it when its
   current contents are uncertain.

8. Preserve existing API contracts.

9. Preserve exact evaluator request and response fields.

10. Do not introduce incompatible dependencies.

11. Use Java 17-compatible language features.

12. Use constructor-based dependency injection.

13. Keep controllers lightweight.

14. Keep business logic inside appropriate services.

15. Keep database access inside repositories.

16. Use DTOs instead of exposing JPA entities.

17. Validate all external request data.

18. Enforce authorization and resource ownership.

19. Never trust client-provided identity information.

20. Use transactions for multi-step business operations.

21. Enforce critical invariants at the database level.

22. Design concurrent operations to prevent race conditions.

23. Make asynchronous consumers idempotent.

24. Never perform rider dispatch directly in HTTP requests.

25. Never expose secrets, passwords or internal stack traces.

26. Never modify previously applied Flyway migrations.

27. Introduce new migrations for database schema changes.

28. Add exception handlers based on actual feature needs.

29. Do not use broad exception handling to hide programming
    errors.

30. Verify compilation and runtime behavior at logical
    checkpoints.

31. Do not skip failing tests to claim build success.

32. Do not repeatedly troubleshoot resolved issues without
    checking the documented resolution.

33. Keep production and test configuration separate.

34. Update this file after completing major milestones.

35. Create Git checkpoints after stable implementations.

36. Clearly distinguish implemented, tested and verified
    functionality.

37. Disclose assumptions, limitations and unresolved blockers.

38. Do not claim that the system is error-free or production
    ready without supporting verification.

39. Prioritize correctness, security and business requirements
    over unnecessary architectural complexity.

40. Before deployment, verify all required evaluator contracts
    against the original hackathon specification.

---

## 33. Definition of Done

A feature is considered complete when:

- Its business requirements are understood.
- Its implementation is complete.
- Required validation is implemented.
- Authorization and ownership are enforced.
- Database constraints are preserved.
- Relevant concurrency scenarios are addressed.
- Error responses are consistent.
- Existing functionality remains compatible.
- Relevant tests pass.
- Application startup is verified.
- API behavior is verified.
- Documentation is updated.
- Remaining limitations are recorded.

A successful Maven build alone is not sufficient to mark
a feature fully verified.

---

## 34. Current Project Status

Phase 0:

COMPLETED

Phase 1:

IN PROGRESS

Authentication implementation:

COMPLETED

Authentication manual verification:

13/18 checks confirmed

Database actor schema:

VERIFIED

Database actor relationships:

VERIFIED

JWT test configuration:

VERIFIED

Latest Maven build:

BUILD SUCCESS

Latest authentication Git checkpoint:

PENDING CONFIRMATION OF COMMIT AND PUSH

Evaluation actor provisioning:

NOT STARTED

Order management:

NOT STARTED

Payment processing:

NOT STARTED

Rider location tracking:

NOT STARTED

Asynchronous dispatch:

NOT STARTED

Real-time tracking:

NOT STARTED

AI customer support:

NOT STARTED

Bonus features:

NOT STARTED

Deployment:

NOT STARTED

---

## 35. Current Task

Phase 1.10 — Evaluation Actor Provisioning API

Immediate next implementation:

Phase 1.10.1 — Evaluation Configuration and Feature Flag

Objectives:

- Bind evaluation configuration safely.
- Preserve EVAL_ENABLED=false by default.
- Prepare conditional evaluation functionality.
- Avoid affecting existing authentication APIs.
- Avoid exposing evaluation functionality unintentionally.
- Preserve exact evaluator contracts.
- Reuse existing actor entities, repositories and JWT service.
- Preserve database transaction integrity.

Before implementing:

- Save the updated PROJECT_STATE.md.
- Review and commit current authentication changes.
- Push the checkpoint to GitHub.
- Verify that the working tree is clean.

Outstanding authentication verification must remain tracked
until explicitly completed.

---

## 36. Project Completion Checklist


#### Phase 0 — Project infrastructure 

**Status: Implementation completed; core tests passed.**

1. Spring Boot project setup with Java 17
2. PostgreSQL database configuration
3. Redis configuration
4. RabbitMQ configuration
5. Docker Compose infrastructure
6. Maven dependencies and configuration
7. Git and GitHub repository setup
8. PROJECT_STATE.md documentation

#### Phase 1 — Authentication and actor management 

**Status: Implementation completed; core tests passed.**

1. Database migrations using Flyway 
2. User, Rider and Restaurant entities
3. Repository layer
4. Global exception handling
5. Request validation
6. JWT authentication
7. Role-Based Access Control (RBAC)
8. BCrypt password encryption (hashing)
9. Customer, Rider and Restaurant registration
10. Login API
11. Automatic evaluation actor provisioning
12. Evaluation feature flag
13. Successful Maven build 
14. Successful evaluation API provisioning test

### Phase 2 — Order management 

**Status: Implementation completed; core tests passed.**

1. Order, OrderItem and OrderEvent database migrations
2. Order entities and repository layer
3. Order request and response DTOs
4. Order status enumeration
5. Order creation API
6. Order retrieval API
7. Order status update API
8. Customer-scoped idempotent order creation
9. SHA-256 request hashing
10. Automatic order total calculation
11. Order request validation
12. Role-based and ownership-based authorization
13. Order lifecycle transition validation
14. Payment prerequisite enforcement
15. Order cancellation and refund-required flag
16. Transactional order event history
17. Pessimistic locking for order updates
18. Duplicate order prevention
19. Repeated cancellation handling
20. Automatic JWT token management in Postman
21. Successful Maven build
22. Successful Postman API testing
23. Successful PostgreSQL data consistency verification


### Phase 3 — Payment Webhook and Security - Completed

**Status: Implementation completed; core tests passed.**

1. Created V4 Flyway migration for the payment_events table.
2. Implemented PaymentEvent entity and repository.
3. Implemented payment webhook request and response DTOs.
4. Configured payment webhook secret and timestamp tolerance.
5. Implemented HMAC-SHA256 signature verification using the raw request body.
6. Implemented 300-second webhook timestamp tolerance.
7. Implemented POST /api/payments/webhook.
8. Implemented transactional payment processing.
9. Implemented duplicate payment event protection.
10. Implemented duplicate order payment prevention.
11. Enforced successful payment before restaurant acceptance.
12. Implemented refund-required handling for cancelled paid orders.
13. Verified all eight payment security scenarios.
14. Verified successful signed payment processing.
15. Verified cancellation after successful payment.
16. Verified payment received after cancellation.
17. Verified duplicate event rejection and rejected event rollback.
18. Verified payment records, order status and refund flags in PostgreSQL.
19. Successfully executed Maven clean verify.

**Pending for Phase 9:** Concurrent payment integration tests.


### Phase 4 — Redis GEO and rider location tracking

**Status: Implementation completed; core tests passed.**

1. Implemented rider location update API.
2. Implemented latitude and longitude validation.
3. Secured location updates using JWT and rider ownership authorization.
4. Implemented Redis GEO storage using `riders:geo`.
5. Implemented rider heartbeat tracking using `riders:lastseen`.
6. Implemented atomic location and heartbeat updates using Redis Lua scripts.
7. Implemented nearest-rider geographical search within a configurable 5 km radius.
8. Implemented distance-based rider ordering.
9. Implemented automatic offline detection after 60 seconds of inactivity.
10. Implemented scheduled offline rider cleanup every 5 seconds.
11. Implemented stale-rider filtering during geographical search.
12. Implemented automatic rider reconnection through fresh location updates.
13. Integrated automatic Redis location initialization with evaluation actor provisioning after database commit.
14. Verified Redis geographical storage, timestamps and nearest-rider search.
15. Passed all seven location API security and validation tests.
16. Verified automatic offline detection and rider reconnection.
17. Verified evaluation rider location initialization.
18. Added seven Java integration tests using an isolated Redis database.
19. Completed Maven build verification successfully.

#### Phase 5 — Asynchronous Rider Dispatch and Capacity Management

**Status: Implementation completed; core tests passed.**

1. Implemented asynchronous rider dispatch using RabbitMQ.
2. Implemented transactional outbox with publisher confirmations and automatic retries.
3. Implemented nearest online rider selection using Redis GEOSEARCH.
4. Implemented atomic rider capacity reservation and release.
5. Implemented rider offer creation with a 30-second expiration.
6. Implemented automatic dispatch retries and recovery scheduling.
7. Implemented rider offer listing and acceptance APIs.
8. Implemented pessimistic locking and duplicate assignment prevention.
9. Implemented idempotent offer acceptance.
10. Integrated dispatch with the order lifecycle.
11. Implemented capacity release on delivery, cancellation and offer expiration.
12. Verified pending-offer and assigned-rider cancellation.
13. Verified expired-offer rejection and duplicate acceptance.
14. Passed all three concurrency integration tests.
15. Verified RabbitMQ outage recovery, outbox publishing and subsequent rider assignment.
16. Verified unauthenticated offer acceptance rejection.

**Pending for Phase 9:**
- Confirm remaining unauthorized acceptance scenarios (T5.1–T5.3).
- Optimize retry-event accumulation during prolonged broker outages.
- Perform full regression and load testing.

### Phase 6 — Live Tracking and ETA Calculation.

**Status: Implementation completed; core tests passed.**

1. Implemented real-time order tracking using Server-Sent Events (SSE).
2. Implemented customer tracking API at `GET /api/orders/{orderId}/track`.
3. Secured tracking using JWT, role-based authorization and customer ownership validation.
4. Implemented initial order snapshots containing order status, rider location and ETA.
5. Implemented real-time order status, payment, rider assignment and location events.
6. Implemented multiple simultaneous SSE connections for the same order.
7. Implemented configurable heartbeat intervals and SSE connection timeouts.
8. Implemented Haversine distance calculation and configurable road distance estimation.
9. Implemented dynamic ETA calculation in seconds and minutes.
10. Implemented distance-based promised delivery timestamps.
11. Implemented ETA calculation based on order status, preparation time and rider movement.
12. Implemented stale and offline rider location exclusion from tracking responses.
13. Implemented transaction-aware event publishing after successful database commits.
14. Implemented rider-specific active order lookup to optimize tracking updates.
15. Implemented order-level synchronization to protect concurrent tracking operations.
16. Implemented a configurable bounded asynchronous tracking executor.
17. Implemented a dedicated heartbeat scheduler.
18. Implemented terminal SSE connection cleanup for delivered and cancelled orders.
19. Verified tracking API security and customer ownership authorization.
20. Verified idempotent order creation and promised delivery timestamp preservation.
21. Verified initial snapshots, heartbeat events and real-time status updates.
22. Verified live rider movement and dynamic ETA reduction.
23. Verified offline rider handling and reconnection.
24. Verified simultaneous tracking connections and final DELIVERED events on both connections.
25. Verified zero ETA after delivery and heartbeat termination on both connections.
26. Completed Maven build and regression verification successfully.

**Known limitations:** Transport-level SSE closure was not independently confirmed. Proactive offline notifications, distributed SSE broadcasting and durable event replay are outside the current implementation scope. Evaluation-scale performance verification remains pending in Phase 9.

### Phase 7 — AI Customer Support and Delay Classification

Status: COMPLETED

#### Implemented
- Spring AI integration with Google Gemini.
- Configurable Gemini 3.5 Flash Lite model.
- Customer support endpoint: POST /api/support/ask.
- Read-only AI tools:
    - listMyOrders
    - getOrder
    - getOrderTimeline
    - getDelayReason
- Customer ownership and role-based authorization.
- Backend-controlled, fact-based customer responses.
- Customer-friendly status, ETA and delay explanations.
- Evidence-based delay classification.
- Admin delay report: GET /api/support/delays.
- Deterministic fallback during AI provider failures.
- AI tool execution and failure diagnostic logging.
- Standardized request validation and error responses.

### Verification
- Customer support endpoint: PASS
- Cross-customer access protection: PASS
- Unauthorized role protection: PASS
- Request validation: PASS
- Order history and recent orders: PASS
- Delay classification tests: PASS
- Dispatch concurrency regression tests: PASS
- AI provider fallback: PASS
- Gemini tool execution: PASS
- Prompt-injection response test: PASS
- Maven clean verify: BUILD SUCCESS

### Known Limitations
- External AI provider availability and quotas.
- Future model compatibility requires verification.
- Prompt-injection testing is not exhaustive.
- Full-scale performance verification remains in Phase 9.

### Next Phase
Phase 8 — Bonus Features and Advanced Optimizations.