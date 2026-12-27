# Tomato Live — Architecture and design decisions

This document embeds five Mermaid diagrams directly and provides the detailed engineering reference for the [project README](../README.md).

## 1. System overview

The application is a modular monolith: one Spring Boot deployable with distinct authentication, actor, order, payment, location, dispatch, tracking, support, outbox and evaluation responsibilities. Durable business state belongs to PostgreSQL; Redis holds ephemeral geospatial and rate-limit state; RabbitMQ decouples dispatch from HTTP requests.

```mermaid
flowchart TD
    C[Customer] --> API[Spring Boot REST API]
    R[Restaurant] --> API
    D[Rider] --> API
    A[Admin] --> API
    API --> O[Orders and payments]
    API --> L[Location ingestion]
    API --> S[AI support]
    O --> P[(PostgreSQL)]
    L --> G[(Redis GEO)]
    O --> B[Transactional outbox]
    B --> Q[RabbitMQ]
    Q --> W[Dispatch worker]
    W --> G
    W --> P
    S --> P
    S --> AI[Gemini]
    O --> T[SSE tracking and ETA]
    L --> T
    W --> T
    T --> C
```

## 2. Module responsibilities

| Module | Responsibility |
|---|---|
| Auth / actor | Registration, JWT issuance, role and ownership checks, actor identities |
| Order | Idempotent creation, lifecycle, items, events and cancellation |
| Payment | Raw-body HMAC verification, timestamp checks, replay protection |
| Location | Redis geospatial coordinates and last-seen filtering |
| Dispatch | Candidate search, offers, capacity reservations, expiry and recovery |
| Outbox | Durable queue publication with confirms and retry |
| Tracking | Authorized SSE subscriptions, snapshots and ETA |
| Support | Read-only AI tools, grounded responses and delay classification |
| Evaluation | Feature-flagged synthetic actor provisioning |
| Common / security | Validation, error responses, rate limits and configuration |

## 3. Order lifecycle

```mermaid
stateDiagram-v2
    [*] --> PLACED
    PLACED --> ACCEPTED: Verified payment and restaurant acceptance
    ACCEPTED --> READY: Restaurant
    READY --> PICKED_UP: Assigned rider
    PICKED_UP --> DELIVERED: Assigned rider
    PLACED --> CANCELLED: Authorized cancellation
    ACCEPTED --> CANCELLED: Authorized cancellation
    READY --> CANCELLED: Admin cancellation
    DELIVERED --> [*]
    CANCELLED --> [*]
```

Ownership and role checks apply before mutation. Same-state authorized retries return the existing state. Paid cancellation sets `refund_required`; no actual refund is executed. Pending offers and assigned capacity are released transactionally. READY is persisted with a dispatch outbox event in the same database transaction.

## 4. Asynchronous dispatch

```mermaid
flowchart TD
    A[Restaurant marks READY] --> B[Commit order and outbox event]
    B --> C[Publish with broker confirms]
    C --> D[RabbitMQ dispatch worker]
    D --> E[Lock order and check eligibility]
    E --> F[Redis nearby online riders]
    F --> G{Compatible capacity available?}
    G -->|No| H[Schedule retry]
    G -->|Yes| I[Lock rider and reserve slot]
    I --> J[Persist pending offer]
    J --> K{Valid acceptance within 30 seconds?}
    K -->|Yes| L[Commit assignment]
    K -->|Expires| M[Release slot]
    M --> H
    H --> D
    L --> N[Pickup and delivery or permitted cancellation]
    N --> O[Release capacity]
```

The worker uses a default 5 km search radius and a 30-second offer lifetime. Riders silent for 60 seconds are excluded. Expired offers release reserved capacity and trigger another attempt. If no candidate is eligible, retry is scheduled (default five seconds). Recovery periodically revisits expired offers and waiting orders. Queue messages are acknowledged after processing; dead-letter routing handles failed messages. Outbox publication is at-least-once, not exactly-once; idempotent consumers and database guards protect business state against redelivery.

## 5. Concurrency and persistence

### Logical data model

```mermaid
erDiagram
    USERS ||--o| RESTAURANTS : owns
    USERS ||--o| RIDERS : owns
    USERS ||--o{ ORDERS : places
    RESTAURANTS ||--o{ ORDERS : prepares
    RIDERS o|--o{ ORDERS : assigned
    ORDERS ||--|{ ORDER_ITEMS : contains
    ORDERS ||--o{ ORDER_EVENTS : records
    ORDERS ||--o{ PAYMENT_EVENTS : receives
    ORDERS ||--o{ RIDER_OFFERS : generates
    RIDERS ||--o{ RIDER_OFFERS : receives
    ORDERS ||..o{ OUTBOX_EVENTS : logical_reference
```

The ER diagram represents logical entity associations; the outbox association is a logical aggregate reference, not an asserted foreign key. This is a logical overview, not a column-level schema.


PostgreSQL stores users, restaurants, riders, orders, order items, order events, payment events, rider offers and outbox events. Flyway migrations are forward-only; Hibernate validates mappings. The order row is locked before assignment and lifecycle mutations. Candidate rider locks use `FOR UPDATE SKIP LOCKED`; conditional capacity updates and rider locks prevent competing workers from over-reserving slots. Pending offers consume capacity before acceptance. Unique partial indexes prevent multiple pending or accepted offers for an order. Payment event identity and order idempotency constraints protect duplicate processing. The database is authoritative; Redis is not used as a durable assignment lock.

A repeated dispatch message rechecks current order state and existing offers. Acceptance checks ownership, expiry, paid READY state, rider availability and batch compatibility. Delivery or cancellation releases capacity. Race integration tests and simulator assertions provide evidence of these invariants; they do not constitute formal verification.

## 6. Real-time tracking and ETA

The customer or admin subscribes to `GET /api/orders/{id}/track` with a bearer token. The SSE manager maintains per-order connections and sends an initial snapshot. Order changes after commit and location events trigger fresh snapshots; heartbeat interval defaults to 15 seconds, subscription timeout to 30 minutes. Per-order synchronization coordinates subscription and update delivery. Terminal events complete streams. The focused concurrent test validates ten streams, status transitions, controlled movement, decreasing ETA and zero ETA on delivery; it does not independently assert server-side socket closure.

ETA estimates road distance from geographic distance using a configurable factor (default 1.3), average speed (20 km/h), preparation and assignment estimates. Assigned batches use remaining route distance. Missing location can make ETA unavailable; cancelled orders have no ETA. No live traffic or external routing engine is used.

## 7. Bonus features

- Batching: at most two compatible paid READY orders from the same restaurant. Default maximum drop separation is 2 km estimated road distance and maximum additional delay is 300 seconds. Both pickups precede delivery; route order is enforced. The simulator handles the corresponding sequence conflicts. This is a heuristic, not globally optimal routing.
- Surge: demand divided by available effective rider slots; default threshold 1.0. Normal dispatch is nearest-first; surge prioritizes partially occupied compatible riders, preserving distance order within priority. No dynamic pricing is implemented.
- Rate limiting: atomic Redis Lua fixed-window counters, endpoint-specific thresholds, authenticated identity or IP keys, HTTP 429 and Retry-After. Failure policies differ by endpoint; authentication and AI support fail closed, selected operational paths fail open. Evaluation and signed webhook routes have separate protections and are excluded from this limiter.

## 8. Security and grounded support

JWT uses HS256 with a Base64 secret of at least 32 decoded bytes, issuer validation, expiry and actor claims. Passwords use BCrypt. Public registration cannot create admins. Resource ownership is checked in addition to roles. Payment signatures cover the exact raw body and timestamp; replayed events and invalid signatures are rejected. Only verified paid orders can be accepted.

AI support uses authorized read-only order tools through Spring AI/Gemini. Verified backend facts determine the answer; generated text is not trusted as order state. Fallback responses use available verified facts, and delay classification may return UNKNOWN when evidence is insufficient. Admin delay reports aggregate classified reasons. No AI tool mutates orders.

## 9. Deployment topology

```mermaid
flowchart TD
    U[Judges and API clients] -->|HTTPS| R[Render Spring Boot container]
    R --> N[(Neon PostgreSQL)]
    R --> K[(Render Key Value Redis)]
    R --> Q[CloudAMQP RabbitMQ]
    R --> G[Google Gemini API]
    H[GitHub main] --> C[GitHub Actions Maven and Docker]
    C -->|Successful checks| R
```

Local development uses Compose for PostgreSQL, Redis and RabbitMQ; production Compose also runs the application container as a non-root user. Public deployment uses managed dependencies in Singapore. Runtime credentials are supplied via environment variables. Evaluation provisioning and the known mock payment secret are intentional for synthetic judging only; disable or replace them afterwards. The public evaluation hook is not suitable for unrestricted production traffic.

## 10. Performance evidence and scaling boundaries

The final cloud run submitted 300 orders in 116.391 seconds with 100 riders, delivered all 300 during load, observed maximum accepted load two, and reported no errors. Total elapsed time was 716.438 seconds; P95 creation latency was 7.391 seconds. An earlier run failed after SSL EOF errors; safe bounded retries and staggered polling preceded the successful run. Redis health latency warnings were observed, but the exact root cause of the earlier failure was not established.

The free-tier deployment has 0.15 CPU and 512 MB memory. The successful test establishes the reported synthetic workload, not sustained 50,000 orders/day or a production latency SLA. Five-second rider pings are a client scheduling target; slow requests can delay actual pings. The simulator measures observed accepted assignments, not every database reservation. Multi-instance deployment would require distributed tracking event fan-out, coordinated subscription handling, capacity benchmarking and operational monitoring. These are future scaling considerations, not claimed implemented features.

## 11. Design decisions and trade-offs

| Decision | Rationale | Trade-off |
|---|---|---|
| Modular monolith | Clear module boundaries with one deployable | Modules scale together |
| PostgreSQL transactions and locks | Durable assignment and capacity invariants | Lock contention under bursts |
| Redis GEO | Efficient nearby-rider lookup and transient location state | Location freshness depends on pings and Redis availability |
| RabbitMQ and transactional outbox | Decouple HTTP from dispatch and recover publication failures | Eventual dispatch and possible duplicate messages |
| SSE | Simple server-to-client tracking over HTTP | Persistent connections and instance-local subscriptions |
| Heuristic ETA and batching | Fast estimates without external routing dependencies | No traffic-aware or globally optimal routes |
| Grounded AI tools | Answers derived from authorized order facts | Provider latency and fallback behavior |
| Free managed infrastructure | Public evaluation without hosting expenditure | Limited compute and variable network latency |
