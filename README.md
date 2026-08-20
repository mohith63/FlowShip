# FlowShip — Distributed Fulfillment & Delivery Orchestration Platform

FlowShip extends the original **FulfillOps** event-driven order fulfillment platform with delivery
orchestration. The FulfillOps foundation remains responsible for orders, inventory, payment,
warehouse operations, and the operator console. FlowShip adds a Shipping Service, a versioned gRPC/
Protobuf contract, durable dispatch requests, idempotent shipment creation, retry/recovery behavior,
shipping telemetry, and Docker Compose/Kubernetes integration.

The original project attribution and [MIT License](LICENSE) are preserved. Existing package names and
image names retain `fulfillops` where changing them would be a disruptive refactor.

[![CI](https://github.com/AhmedKamal-41/FullOps/actions/workflows/ci.yml/badge.svg)](https://github.com/AhmedKamal-41/FullOps/actions/workflows/ci.yml)
[![CodeQL](https://github.com/AhmedKamal-41/FullOps/actions/workflows/codeql.yml/badge.svg)](https://github.com/AhmedKamal-41/FullOps/actions/workflows/codeql.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 4.1](https://img.shields.io/badge/Spring%20Boot-4.1-6DB33F)
![Kafka](https://img.shields.io/badge/Apache%20Kafka-event--driven-231F20)
![React + TypeScript](https://img.shields.io/badge/React%20%2B%20TypeScript-19-3178C6)
![Maven](https://img.shields.io/badge/build-Maven-C71A36)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

<p align="center">
  <img
    src="docs/screenshots/02-overview.png"
    alt="FulfillOps operations overview showing fulfillment KPIs, backlog, incidents, and pipeline health"
    width="900"
  >
</p>

> Every customer, product, order, credential, warehouse, and financial outcome in this repository is
> fictional demo data. The payment service is a deterministic simulator; no real money or personal
> data is handled.

## Table of contents

- [Overview](#overview)
- [My Extensions](#my-extensions)
- [Key features](#key-features)
- [Engineering highlights](#engineering-highlights)
- [Architecture](#architecture)
- [Order lifecycle](#order-lifecycle)
- [Technology stack](#technology-stack)
- [Security implementation](#security-implementation)
- [Reliability, idempotency, and recovery](#reliability-idempotency-and-recovery)
- [Operations and KPIs](#operations-and-kpis)
- [Screenshots](#screenshots)
- [Event and data model](#event-and-data-model)
- [Testing strategy](#testing-strategy)
- [Local setup](#local-setup)
- [Running with Docker Compose](#running-with-docker-compose)
- [Environment variables](#environment-variables)
- [Demo instructions](#demo-instructions)
- [Common commands](#common-commands)
- [Project structure](#project-structure)
- [Known limitations](#known-limitations)
- [Future improvements](#future-improvements)
- [License](#license)

## Overview

Order fulfillment systems fail in the seams between services: an order is placed but stock is never
reserved, a payment is charged but fulfillment never starts, or a warehouse update never makes it back
to the order a customer is watching. FulfillOps is built around that unhappy path — a small but
realistic fulfillment pipeline where failures are expected, detected, and recovered from.

An order travels from placement through inventory reservation, payment authorization, and warehouse
dispatch as four independently deployable services. They coordinate through versioned Kafka events
rather than shared databases or synchronous call chains, so one service being slow or down never
corrupts another's data. When a step fails partway through, the system compensates: it releases
reserved stock, refunds the simulated payment, and — when it cannot safely auto-resolve — hands an
operator a reviewable incident instead of silently losing or duplicating the order.

The operations console gives an operator the other half: KPI dashboards, an SLA-aware work queue,
per-order timelines stitched from every service's events, an incident acknowledge/assign/resolve
workflow, low-stock signals, and dead-letter replay. Together the backend and console demonstrate
Java and Spring Boot service design, Kafka choreography, transactional messaging, concurrency-safe
data handling, reliability and failure recovery, and an operations-focused frontend.

When warehouse work reaches `PACKED`, FlowShip durably records a shipping request. A background
dispatcher calls Shipping Service over gRPC; Shipping Service creates one shipment per stable request
ID and returns its tracking number. Fulfillment stores that tracking number and advances the work to
`DISPATCHED` in one transaction. A temporary shipping outage leaves the fulfillment `PACKED` and the
request retryable instead of losing the delivery handoff.

## My Extensions

The FlowShip work added on top of the original FulfillOps foundation is deliberately scoped:

- **Shipping Service** with its own `shipping_db`, Flyway migration, health endpoint, and non-root
  container image.
- **gRPC/Protobuf contract** in `contracts/grpc-contracts`, shared as a generated-code Maven module by
  Fulfillment and Shipping without coupling their domain models.
- **Durable shipping request pattern** in Fulfillment: moving to `PACKED` atomically creates a stable
  request row; a scheduled dispatcher claims due work and calls Shipping Service.
- **Idempotent shipment creation** using a unique request ID, so a lost gRPC response or redelivery
  returns the already-created shipment and never creates a second one.
- **Retry and recovery** with persisted attempt count, next-attempt time, last error, exponential
  backoff, and `FAILED_RETRYABLE`/`COMPLETED` states. Fulfillment remains `PACKED` until success.
- **Tests** covering the gRPC boundary, idempotency, successful dispatch, unavailable Shipping,
  persisted retry metadata, and recovery. The full reactor currently contains 308 passing tests.
- **Metrics and traces** for gRPC requests/failures, shipment creation/duplicates, dispatch
  success/retry, and OpenTelemetry propagation from the Fulfillment dispatcher into Shipping.
- **Kubernetes integration** for Shipping deployment/service, configuration/secrets, network policy,
  disruption budget, and the kind overlay. This repository uses Kustomize; it does not claim Helm or
  a managed Kubernetes deployment.

## Key features

- **Idempotent order placement** — a reused idempotency key returns the original result; the same key
  with a different payload is rejected as a conflict, so a retrying client never creates a duplicate
  order or a silent wrong one.
- **Race-safe inventory reservations** — concurrent orders for the same SKU can never oversell;
  stock is reserved under database locking, and the loser retries rather than corrupting the count.
- **Deterministic payment simulator** — authorizations, declines, and refunds are decided by seeded
  amounts, so failure and retry behavior is reproducible in demos and tests without any real gateway.
- **Warehouse and shipping state machine** — operators advance `PICKING → PACKED`; successful
  shipment creation advances `PACKED → DISPATCHED`, after which delivery can reach `DELIVERED`.
- **Event-driven cancellation and compensation** — a cancellation releases stock, refunds payment,
  and cancels the fulfillment, finalizing only once every required compensation is confirmed.
- **Dead-letter persistence and audited replay** — a message that exhausts its retry budget is stored
  intact; an ADMIN can replay the original persisted event by id, never by supplying a new payload.
- **Stuck-order reconciliation** — a background job finds orders that stopped making progress and
  either safely nudges them or escalates them to human review.
- **Operator work queue** — a searchable, filterable, SLA-breach-aware backlog of live orders.
- **KPI and backlog dashboards** — throughput, stage durations, cancellation and failure rates, and
  messaging backlogs, each with a documented formula.
- **Incident workflow** — acknowledge, assign, and resolve incidents, with a full audited action
  history per order.
- **Low-stock signals** — SKUs that cross a threshold surface to operators via an edge-triggered event.
- **CSV export** — the work queue exports for offline triage.
- **Keycloak authentication and role authorization** — CUSTOMER, OPERATOR, and ADMIN roles enforced
  at both the URL and service layers.
- **Distributed tracing, metrics, dashboards, and alerts** — one order follows as a single trace
  across Kafka and the Fulfillment-to-Shipping gRPC hop.

## Engineering highlights

- **Database per service, no cross-service reads.** Each service owns one PostgreSQL database and has
  no network or credential access to another's — preventing the hidden coupling of a distributed
  monolith where one schema change silently breaks another service.
- **Transactional outbox.** Each service writes an event to an `outbox_event` table in the same
  transaction as its state change; a relay publishes it afterward. This prevents the classic gap where
  a database commit succeeds but the Kafka publish fails (or vice versa), leaving the rest of the
  system unaware of a change that happened.
- **Idempotent inbox consumers.** Every consumer records `(event_id, consumer_name)` and skips events
  it has already applied, so Kafka's redelivery can never double-reserve stock, double-charge, or
  double-create a fulfillment.
- **Versioned JSON Schema event contracts.** Events are validated against schemas in `contracts/`
  rather than a shared Java module, preventing the build-time coupling a shared model reintroduces; a
  breaking change ships as a new `eventVersion`.
- **At-least-once delivery, made correct by design.** The system assumes redelivery everywhere and
  never claims exactly-once — correctness comes from the inbox plus database uniqueness constraints,
  not from a delivery guarantee Kafka cannot give.
- **Optimistic locking prevents overselling.** Stock levels carry a `version` column; a concurrent
  reservation that loses the compare-and-swap retries in a fresh transaction rather than writing a
  negative quantity.
- **Compensation by choreography.** Each service releases, refunds, or cancels what it owns in
  response to a cancellation event — no central coordinator reaches into another service to undo work.
- **Bounded retry, then dead-letter.** Consumers use Spring Kafka's `@RetryableTopic` with exponential
  backoff; a non-retryable business rejection skips retries entirely, and a poison message is routed
  to a dead-letter topic instead of blocking its partition.
- **Reconciliation under a PostgreSQL advisory lock.** The stuck-order job holds a session-scoped
  advisory lock on one dedicated connection for the whole pass, so exactly one instance ever acts —
  preventing two schedulers from double-nudging the same order.
- **Rebuildable operations projection.** Order Service's read model is recomputed from its own durable
  tables, not by replaying Kafka (whose retention is finite), so it is always reconstructable.
- **Redis failure fallback.** Every cache read is wrapped so a Redis outage degrades straight to
  PostgreSQL and shows up only as a metric, never a failed request — the cache is never a system of
  record.
- **Resilience4j retry and circuit breaker** around the payment provider call, wired from the
  framework-agnostic core libraries; a business decline is a return value, never an exception, so it
  can never trip the breaker.
- **RFC 9457 Problem Details** for every HTTP error — no stack traces or secrets leak to a caller.
- **OpenTelemetry context propagation** across HTTP, Kafka, and the outbox boundary, so an order is
  one continuous trace end to end.
- **Testcontainers integration tests** exercise the parts that are only real against real
  infrastructure — migrations, outbox/inbox, concurrency, retry/DLT, saga, and reconciliation.

## Architecture

Five backend services are split by business capability, each owning its own database. The original
four coordinate through Kafka events. Fulfillment invokes Shipping over gRPC only after first making
the intent durable in its own database. The React console talks to HTTP APIs and never touches a
database or Kafka directly.

| Component | Responsibility | Main technology |
|---|---|---|
| Order Service | Order lifecycle, cancellation, reconciliation, operations projection | Spring Boot, PostgreSQL, Kafka |
| Inventory Service | Products, stock, race-safe reservations and releases | Spring Boot, PostgreSQL, Redis, Kafka |
| Payment Service | Deterministic authorization, declines, refunds, provider resilience | Spring Boot, PostgreSQL, Resilience4j, Kafka |
| Fulfillment Service | Warehouse workflow, durable shipping requests, dispatch retries, tracking | Spring Boot, PostgreSQL, Kafka, gRPC client |
| Shipping Service | Idempotent shipment creation and carrier/tracking allocation | Spring Boot, PostgreSQL, gRPC server |
| Ops Console | KPIs, work queue, order timelines, incidents, fulfillment actions | React, TypeScript |
| Identity | Authentication and CUSTOMER/OPERATOR/ADMIN roles | Keycloak |
| Observability | Metrics, traces, dashboards, and alerting | Prometheus, Tempo, Grafana, OpenTelemetry |

```mermaid
flowchart LR
  Customer["Customer / Ops Console"] -->|REST + JWT| Order
  subgraph Services["Five services — a database each, no shared tables"]
    Order["Order Service"]
    Inventory["Inventory Service"]
    Payment["Payment Service"]
    Fulfillment["Fulfillment Service"]
    Shipping["Shipping Service"]
  end
  Order -->|OrderPlaced| Kafka(("Kafka<br/>versioned events"))
  Inventory -->|Reserved / Rejected / Released / LowStock| Kafka
  Payment -->|Authorized / Declined / Refunded| Kafka
  Fulfillment -->|Assigned / StatusChanged| Kafka
  Kafka --> Order
  Kafka --> Inventory
  Kafka --> Payment
  Kafka --> Fulfillment
  Fulfillment -->|"durable request + gRPC CreateShipment"| Shipping
  Order --- OrderDB[("order_db")]
  Inventory --- InvDB[("inventory_db")]
  Payment --- PayDB[("payment_db")]
  Fulfillment --- FulDB[("fulfillment_db")]
  Shipping --- ShipDB[("shipping_db")]
```

Deeper design, data ownership, the full state machine, and the key engineering decisions are in
[`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

## Order lifecycle

1. A customer submits an order with an idempotency key.
2. Order Service persists the order and an `OrderPlaced.v1` outbox event atomically.
3. Inventory Service reserves or rejects stock.
4. Payment Service authorizes or declines the simulated payment.
5. Fulfillment Service assigns warehouse work.
6. An operator claims the work and advances it through `PICKING` to `PACKED`.
7. Fulfillment atomically creates a durable shipping request while entering `PACKED`.
8. The dispatcher calls Shipping Service's `CreateShipment` gRPC method with that stable request ID.
9. Shipping idempotently creates a shipment and returns its carrier and tracking number.
10. Fulfillment stores the tracking number, marks the request `COMPLETED`, and moves to `DISPATCHED`.
11. Order Service consumes the fulfillment event and advances its operations projection.

```mermaid
sequenceDiagram
    participant C as Customer
    participant O as Order Service
    participant K as Kafka
    participant I as Inventory Service
    participant P as Payment Service
    participant F as Fulfillment Service
    participant S as Shipping Service
    participant Op as Operator / Ops Console

    C->>O: POST /orders (Idempotency-Key)
    O->>K: OrderPlaced.v1 (via outbox)
    K->>I: OrderPlaced.v1
    I->>K: InventoryReserved.v1
    K->>P: InventoryReserved.v1
    P->>K: PaymentAuthorized.v1
    K->>F: PaymentAuthorized.v1
    F->>K: FulfillmentAssigned.v1
    K->>O: status events (advance projection)
    Op->>F: advance PICKING → PACKED
    F->>F: persist shipping request with PACKED
    F->>S: CreateShipment(request_id) over gRPC
    S->>S: idempotently create shipment
    S-->>F: shipment_id + tracking_number
    F->>F: store tracking#59; advance DISPATCHED
    F->>K: FulfillmentStatusChanged.v1
    K->>O: status events
```

**Cancellation and compensation.** A cancellation before dispatch releases stock, refunds the payment,
and cancels the fulfillment — each service reacting independently to `OrderCancellationRequested.v1`
and Order Service finalizing to `CANCELLED` only once every required compensation is confirmed. A
declined payment or rejected inventory triggers the same choreography automatically. A cancellation at
or after dispatch is never automated — goods are in transit, so it becomes an operator incident.

## Technology stack

| Layer | Technology |
|---|---|
| Language / runtime | Java 21 |
| Backend framework | Spring Boot 4.1, Spring Data JPA, Spring Security OAuth2 Resource Server |
| Messaging | Apache Kafka (Spring Kafka `@RetryableTopic`) |
| Service RPC | gRPC with versioned Protobuf contracts |
| Persistence | PostgreSQL, Flyway migrations |
| Cache | Redis (disposable caches only) |
| Resilience | Resilience4j (retry + circuit breaker) |
| Identity | Keycloak (OIDC) |
| Frontend | React 19, TypeScript, TanStack Query, Vite |
| Build | Maven (wrapper included) |
| Backend testing | JUnit 5, Mockito, Testcontainers, ArchUnit |
| Frontend / e2e testing | Vitest, Playwright |
| Load testing | k6 |
| Observability | OpenTelemetry, Micrometer, Prometheus, Grafana, Tempo |
| Packaging | Docker Compose, Kubernetes (Kustomize), Terraform (AWS reference) |
| CI/CD | GitHub Actions, Dependabot, CodeQL |

## Security implementation

- **Keycloak OIDC** issues tokens; each service is a native Spring Security OAuth2 Resource Server that
  validates them and never issues them.
- **Authorization Code with PKCE** for the browser console; tokens are kept in memory, never in
  `localStorage`.
- **JWT issuer and audience validation** on every request — the token must carry the `fulfillops-api`
  audience.
- **CUSTOMER, OPERATOR, and ADMIN roles**, enforced by URL rules and service-layer ownership checks; a
  non-owner read returns `404`, not `403`.
- **RFC 9457 Problem Details** for every error — no stack traces or secrets leak.
- **No card, bank-account, or SSN handling** — the payment service is a deterministic simulator; all
  credentials and data are fictional.
- **Environment-based secrets** with no defaults; `.env` is git-ignored and never committed. Container
  images run as a non-root user.

Full model and threat summary: [`SECURITY.md`](SECURITY.md).

## Reliability, idempotency, and recovery

Each mechanism below states the failure it prevents, where it lives, and how it is tested.

| Mechanism | Prevents | Where | Tested by |
|---|---|---|---|
| Order-placement idempotency | Duplicate or silently-wrong orders on retry | Order Service command layer | Web-slice + integration tests |
| Transactional outbox | A committed state change whose event never publishes | `outbox_event` + relay, every service | Outbox relay integration tests |
| Inbox deduplication | Double-processing under redelivery | `(event_id, consumer_name)` inbox, every consumer | Duplicate-delivery integration tests |
| Reservation locking | Overselling under concurrent demand | Inventory Service, `SELECT … FOR UPDATE` + optimistic version | Reservation concurrency integration tests |
| Bounded retry → dead-letter | A poison message blocking its partition | Spring Kafka `@RetryableTopic` + `@DltHandler` | Poison-message integration tests |
| Exact-payload replay | Injecting a fabricated event during recovery | ADMIN dead-letter endpoint (replays by id) | Dead-letter replay controller tests |
| Compensation | A half-completed order left inconsistent | Choreographed release/refund/cancel per service | Cancellation saga integration tests |
| Reconciliation (advisory lock) | Stuck orders lost silently; double-nudging | Order Service scheduler under `pg_advisory_lock` | Reconciliation integration tests |
| Circuit breaker | Hammering a failing payment provider | Resilience4j around the provider call | Payment resilience unit tests + failure scenario |
| Redis fallback | A cache outage becoming a failed request | Wrapped cache reads → PostgreSQL | Redis-outage failure scenario |
| Durable shipping request | A `PACKED` fulfillment losing its shipping handoff | Fulfillment `shipping_requests` table | Shipping dispatch integration tests |
| Idempotent shipment creation | Duplicate shipments after retry/ambiguous response | Shipping unique request ID | Shipping gRPC integration tests |
| Persisted shipping retry | Shipping outage causing loss or premature dispatch | Attempt/error/next-attempt metadata | Unavailable-Shipping tests + Compose validation |

Delivery is **at least once, never exactly once** — the project does not claim otherwise. See
[`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md#at-least-once-delivery-and-idempotency).

## Operations and KPIs

The console lets an operator inspect KPIs, filter the work queue, identify SLA breaches, inspect order
timelines, acknowledge/assign/resolve incidents, replay dead-lettered events, manage fulfillment
states, monitor low-stock signals, and export CSV data.

| KPI | Operational use |
|---|---|
| Order throughput | Understand incoming and completed workload |
| Stage duration | Find slow fulfillment stages |
| SLA breach count | Prioritize delayed work |
| Cancellation rate | Detect downstream problems |
| Payment technical-failure rate | Identify provider instability |
| DLT backlog | Detect unprocessed event failures |
| Outbox backlog | Detect event-publication problems |
| Manual-touch rate | Measure orders requiring operator intervention |

Every number has an exact formula in [`docs/KPI_DICTIONARY.md`](docs/KPI_DICTIONARY.md). Incident and
recovery playbooks are in [`docs/OPERATIONS_RUNBOOK.md`](docs/OPERATIONS_RUNBOOK.md).

## Screenshots

Captured from the operations console's self-contained demo mode (not a live backend).

| | |
|---|---|
| <img src="docs/screenshots/01-login.png" alt="Keycloak login screen for the operations console" width="420"><br>**Login** — role-based sign-in via Keycloak. | <img src="docs/screenshots/02-overview.png" alt="KPI overview dashboard with throughput, backlog, and incident tiles" width="420"><br>**Overview** — headline KPIs to see pipeline health at a glance. |
| <img src="docs/screenshots/03-work-queue.png" alt="Filterable SLA-aware work queue of live orders" width="420"><br>**Work Queue** — an SLA-aware backlog to prioritize live work. | <img src="docs/screenshots/04-order-detail.png" alt="Single order timeline assembled from every service's events" width="420"><br>**Order Detail** — one order's full timeline across services. |
| <img src="docs/screenshots/05-incidents.png" alt="Incident queue with acknowledge, assign, and resolve actions" width="420"><br>**Incidents** — acknowledge, assign, and resolve exceptions. | <img src="docs/screenshots/06-inventory-risk.png" alt="Low-stock inventory risk view" width="420"><br>**Inventory Risk** — SKUs that crossed a low-stock threshold. |
| <img src="docs/screenshots/07-fulfillment-board.png" alt="Fulfillment board grouped by workflow stage" width="420"><br>**Fulfillment Board** — fulfillments grouped by workflow stage. | |

## Event and data model

Each service owns its own PostgreSQL database — there are no shared tables. Event contracts are JSON
Schema documents; every event uses a common envelope, and its `aggregateId` is normally the order ID
(one documented exception: SKU-scoped low-stock signals). Each service keeps its own outbox and inbox,
and Order Service owns the operations projection built from every service's events.

| Event | Producer | Meaning |
|---|---|---|
| `OrderPlaced.v1` | Order | An order was accepted (`PENDING`). |
| `InventoryReserved.v1` | Inventory | Stock reserved for the order. |
| `InventoryRejected.v1` | Inventory | Not enough stock; nothing reserved. |
| `InventoryReleased.v1` | Inventory | A prior reservation was released (compensation). |
| `PaymentAuthorized.v1` | Payment | Simulated payment authorized. |
| `PaymentDeclined.v1` | Payment | Simulated payment declined (never retried). |
| `PaymentRefunded.v1` | Payment | A prior authorization was refunded. |
| `FulfillmentAssigned.v1` | Fulfillment | A fulfillment was created and assigned (`ASSIGNED`). |
| `FulfillmentStatusChanged.v1` | Fulfillment | The fulfillment moved to a new status (incl. `CANCELLED`). |
| `OrderCancellationRequested.v1` | Order | A cancellation needs compensation from the services holding state. |
| `OrderCancelled.v1` | Order | The order reached the terminal `CANCELLED` state. |
| `OrderRequiresReview.v1` | Order | The order could not be auto-resolved and needs an operator. |
| `InventoryLowStock.v1` | Inventory | A SKU crossed its configured low-stock threshold. |

Full catalog: [`docs/EVENT_CATALOG.md`](docs/EVENT_CATALOG.md). Wire format and schemas:
[`contracts/README.md`](contracts/README.md).

Shipping does not introduce a Kafka topic or event. The handoff is intentionally Fulfillment-owned:
`fulfillment_db.shipping_requests` is the durable request/retry record, while
`shipping_db.shipments` is Shipping Service's idempotent shipment record. Fulfillment publishes the
existing `FulfillmentStatusChanged.v1` event after it stores tracking and reaches `DISPATCHED`.

## Testing strategy

| Layer | Tool | What it verifies |
|---|---|---|
| Unit | JUnit 5, Mockito | Business rules and calculations |
| Web slice | Spring MVC Test, Spring Security Test | Validation and authorization |
| Integration | Testcontainers | PostgreSQL, Kafka, Redis, migrations, concurrency and messaging |
| gRPC integration | Testcontainers + in-process/network gRPC | Shipment idempotency, dispatch, unavailable server, retry persistence |
| Contract | JSON Schema validation | Event examples match their schemas |
| Frontend | Vitest | Components, hooks, and UI behavior |
| End-to-end | Playwright | Operator workflows |
| Performance | k6 | Reproducible load scenarios |
| Architecture | ArchUnit | Service and package boundaries |

Full strategy and commands: [`docs/TESTING.md`](docs/TESTING.md). Raw k6 summaries:
[`docs/evidence/k6/`](docs/evidence/k6/).

## Local setup

**Prerequisites:** JDK 21 and Docker (Maven is bundled via `./mvnw`). Node 20+ for the console.

```bash
# 1. Copy the fictional local environment file
cp .env.example .env

# 2. Start infrastructure (PostgreSQL, Kafka, Redis, Keycloak) and wait until healthy
make infra-up

# 3. Start each service (one per terminal), against the running infra
make run-order
make run-inventory
make run-payment
make run-shipping
make run-fulfillment  # start after Shipping; it connects to localhost:9095

# 4. Start the operations console
cd apps/ops-console && npm install && npm run dev

# 5. Open the console
open http://localhost:5173
```

Sign in with a fictional demo user (`operator.demo` / `OperatorDemo!123`).

## Running with Docker Compose

```bash
make infra-up             # infrastructure only (Postgres, Kafka, Redis, Keycloak)
make demo-up              # infra + observability + all five services, including Shipping
make infra-status         # container health at a glance
make infra-down           # stop, preserving data in named volumes
make infra-down DOWN_ARGS=-v   # DESTRUCTIVE: stop and delete all volumes/data
```

The observability stack (Prometheus, Grafana, Tempo) comes up with `make demo-up`; Grafana is at
`http://localhost:3000`.

### Existing PostgreSQL volumes

The Postgres initialization scripts run only when `postgres-data` is empty. Therefore a volume created
before Shipping Service was added will not contain `shipping_db`. Check without changing data:

```bash
docker exec fulfillops-postgres psql -U postgres -d postgres -tAc \
  "SELECT datname FROM pg_database WHERE datname = 'shipping_db'"
```

If that prints nothing, run this idempotent command from the repository root. It creates only the
missing Shipping role/database and does not delete or recreate the volume:

```bash
set -a; . ./.env; set +a
docker exec -i fulfillops-postgres psql -v ON_ERROR_STOP=1 \
  -U "$POSTGRES_SUPERUSER" -d postgres \
  --set=shipping_password="$SHIPPING_DB_PASSWORD" <<'SQL'
SELECT 'CREATE USER shipping_service WITH PASSWORD ' || quote_literal(:'shipping_password')
WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'shipping_service') \gexec
SELECT 'CREATE DATABASE shipping_db OWNER shipping_service'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'shipping_db') \gexec
REVOKE ALL ON DATABASE shipping_db FROM PUBLIC;
GRANT ALL PRIVILEGES ON DATABASE shipping_db TO shipping_service;
SQL
```

Do not use `make infra-down DOWN_ARGS=-v` for this migration: that command deletes every local named
volume and is unnecessary.

## Environment variables

All values in `.env.example` are fictional and valid only against the local stack. The essentials:

| Variable | Purpose | Safe local example | Sensitive |
|---|---|---|---|
| `ORDER_SERVICE_PORT` | Order Service HTTP port | `8081` | no |
| `SHIPPING_SERVICE_PORT` / `SHIPPING_GRPC_PORT` | Shipping HTTP/management and gRPC ports | `8085` / `9095` | no |
| `DB_HOST` / `DB_PORT` | PostgreSQL host and port | `localhost` / `5432` | no |
| `ORDER_DB_USERNAME` / `ORDER_DB_PASSWORD` | Order Service database credentials | `order_service` / `order-db-local-only-pw` | yes (local-only) |
| `KAFKA_BOOTSTRAP_SERVERS` | Kafka bootstrap address | `localhost:9092` | no |
| `REDIS_HOST` / `REDIS_PASSWORD` | Redis cache | `localhost` / local-only | yes (local-only) |
| `OIDC_ISSUER_URI` | Keycloak realm issuer | `http://localhost:8080/realms/fulfillops` | no |
| `SHIPPING_GRPC_HOST` | Fulfillment's Shipping target when run on the host | `localhost` | no |

The five services each have their own `*_DB_*` credentials. See [`.env.example`](.env.example) for the
complete list.

## Demo instructions

The commands below exercise the real Order → Inventory → Payment → Fulfillment → Shipping
path. They require Bash, `curl`, and Python 3; all users and credentials are fictional/local-only.

Start the complete stack:

```bash
cp .env.example .env
make demo-up
docker compose --env-file .env -f infra/compose/docker-compose.yml \
  -f infra/compose/docker-compose.apps.yml --profile demo ps
```

Obtain the three role-specific tokens and create stocked inventory plus an order:

```bash
token_for() {
  curl -fsS -X POST \
    http://localhost:8080/realms/fulfillops/protocol/openid-connect/token \
    -d grant_type=password -d client_id=fulfillops-cli \
    -d client_secret=fulfillops-cli-local-secret \
    -d "username=$1" -d "password=$2" |
    python3 -c 'import json,sys; print(json.load(sys.stdin)["access_token"])'
}
ADMIN_TOKEN=$(token_for admin.demo 'AdminDemo!123')
CUSTOMER_TOKEN=$(token_for customer.demo 'CustomerDemo!123')
OPERATOR_TOKEN=$(token_for operator.demo 'OperatorDemo!123')

RUN_ID=$(date +%s)
SKU="FLOW-SHIP-$RUN_ID"
curl -fsS -X POST http://localhost:8082/api/v1/products \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H "Idempotency-Key: product-$RUN_ID" \
  -H 'Content-Type: application/json' \
  -d "{\"sku\":\"$SKU\",\"name\":\"FlowShip demo item\",\"description\":\"local demo\"}"
curl -fsS -X POST "http://localhost:8082/api/v1/inventory/$SKU/adjustments" \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H "Idempotency-Key: stock-$RUN_ID" \
  -H 'Content-Type: application/json' \
  -d '{"changeQuantity":10,"reasonCode":"RESTOCK","reasonDetail":"FlowShip demo"}'

ORDER_JSON=$(curl -fsS -X POST http://localhost:8081/api/v1/orders \
  -H "Authorization: Bearer $CUSTOMER_TOKEN" \
  -H "Idempotency-Key: order-$RUN_ID" \
  -H 'Content-Type: application/json' \
  -d "{\"items\":[{\"sku\":\"$SKU\",\"quantity\":1,\"unitPrice\":{\"currencyCode\":\"USD\",\"amount\":\"25.00\"}}]}")
ORDER_ID=$(printf '%s' "$ORDER_JSON" | python3 -c 'import json,sys; print(json.load(sys.stdin)["orderId"])')
echo "order=$ORDER_ID"
```

Wait for Kafka choreography to assign a fulfillment, then claim and progress it. `PACKED` is the
shipping trigger; clients do not supply a tracking number and do not manually mark it dispatched.

```bash
FULFILLMENT_ID=''
for attempt in $(seq 1 60); do
  PAGE=$(curl -fsS 'http://localhost:8084/api/v1/fulfillments?size=100' \
    -H "Authorization: Bearer $OPERATOR_TOKEN")
  FULFILLMENT_ID=$(printf '%s' "$PAGE" | python3 -c \
    'import json,sys; d=json.load(sys.stdin); oid=sys.argv[1]; print(next((x["fulfillmentId"] for x in d["content"] if x["orderId"]==oid), ""))' \
    "$ORDER_ID")
  [ -n "$FULFILLMENT_ID" ] && break
  sleep 1
done
[ -n "$FULFILLMENT_ID" ] || { echo 'fulfillment was not assigned'; exit 1; }

get_fulfillment() {
  curl -fsS "http://localhost:8084/api/v1/fulfillments/$FULFILLMENT_ID" \
    -H "Authorization: Bearer $OPERATOR_TOKEN"
}
version_of() {
  python3 -c 'import json,sys; print(json.load(sys.stdin)["version"])'
}

VERSION=$(get_fulfillment | version_of)
curl -fsS -X POST "http://localhost:8084/api/v1/fulfillments/$FULFILLMENT_ID/claim" \
  -H "Authorization: Bearer $OPERATOR_TOKEN" -H "If-Match: $VERSION"
VERSION=$(get_fulfillment | version_of)
curl -fsS -X PATCH "http://localhost:8084/api/v1/fulfillments/$FULFILLMENT_ID/status" \
  -H "Authorization: Bearer $OPERATOR_TOKEN" -H "If-Match: $VERSION" \
  -H 'Content-Type: application/json' -d '{"newStatus":"PICKING","notes":"demo pick"}'
VERSION=$(get_fulfillment | version_of)
curl -fsS -X PATCH "http://localhost:8084/api/v1/fulfillments/$FULFILLMENT_ID/status" \
  -H "Authorization: Bearer $OPERATOR_TOKEN" -H "If-Match: $VERSION" \
  -H 'Content-Type: application/json' -d '{"newStatus":"PACKED","notes":"demo pack"}'

for attempt in $(seq 1 60); do
  RESULT=$(get_fulfillment)
  STATUS=$(printf '%s' "$RESULT" | python3 -c 'import json,sys; print(json.load(sys.stdin)["status"])')
  [ "$STATUS" = DISPATCHED ] && break
  sleep 1
done
printf '%s\n' "$RESULT" | python3 -m json.tool
```

The final response shows `status: DISPATCHED` and the Shipping-generated `trackingReference`. Inspect
both durable records directly when demonstrating the reliability boundary:

```bash
docker exec fulfillops-postgres psql -U fulfillment_service -d fulfillment_db -x -c \
  "SELECT status, attempt_count, next_attempt_at, last_error, tracking_number FROM shipping_requests WHERE fulfillment_id = '$FULFILLMENT_ID';"
docker exec fulfillops-postgres psql -U shipping_service -d shipping_db -x -c \
  "SELECT shipment_id, request_id, fulfillment_id, carrier, tracking_number, status FROM shipments WHERE fulfillment_id = '$FULFILLMENT_ID';"
```

To demonstrate retry/recovery, stop Shipping immediately before sending the `PACKED` request for a
second fulfillment, then inspect the durable state:

```bash
docker compose --env-file .env -f infra/compose/docker-compose.yml \
  -f infra/compose/docker-compose.apps.yml --profile demo stop shipping-service
# Send the PACKED PATCH shown above for the second fulfillment, then wait for one dispatcher attempt.
docker exec fulfillops-postgres psql -U fulfillment_service -d fulfillment_db -x -c \
  "SELECT f.status, r.status AS request_status, r.attempt_count, r.next_attempt_at, r.last_error FROM fulfillments f JOIN shipping_requests r USING (fulfillment_id) WHERE f.fulfillment_id = '$FULFILLMENT_ID';"
docker compose --env-file .env -f infra/compose/docker-compose.yml \
  -f infra/compose/docker-compose.apps.yml --profile demo start shipping-service
```

While Shipping is unavailable the query must show fulfillment `PACKED`, request `FAILED_RETRYABLE`,
and persisted retry metadata. After restart, the same stable request is retried, completes once, stores
tracking, and advances the fulfillment to `DISPATCHED`.

### Metrics and traces

- Shipping metrics: `http://localhost:8085/actuator/prometheus`
- Fulfillment metrics: `http://localhost:8084/actuator/prometheus`
- Prometheus UI/targets: `http://localhost:9090/targets`
- Grafana: `http://localhost:3000`

```bash
curl -fsS http://localhost:8085/actuator/prometheus | grep '^shipping_'
curl -fsS http://localhost:8084/actuator/prometheus | grep '^shipping_dispatch_'
```

Shipping exposes `shipping_creation_success_total`, `shipping_creation_failed_total`,
`shipping_duplicate_request_total`, `shipping_grpc_requests_total`, and
`shipping_grpc_failures_total`. Fulfillment exposes `shipping_dispatch_success_total` and
`shipping_dispatch_retry_total`. Event-specific counters appear after that path has run.

In Grafana, open **Explore**, choose the provisioned **Tempo** data source, search for service
`fulfillment-service` and span `task shippingDispatcher.dispatch`, then open the result. The trace
shows the dispatcher span, `fulfillment.shipping.dispatch`, the gRPC client
`flowship.shipping.v1.ShippingService/CreateShipment`, and the matching Shipping server span. The
Tempo API is also available at `http://localhost:3200/api/search`.

The original console walkthrough remains in [`docs/DEMO.md`](docs/DEMO.md).

## Common commands

| Command | Purpose |
|---|---|
| `make infra-up` | Start local infrastructure |
| `make infra-down` | Stop infrastructure |
| `make demo-up` | Start the complete containerized demo |
| `make smoke` | Run authentication smoke checks |
| `make verify-all` | Run the broad local verification |
| `./mvnw -B test` | Run backend unit and web-slice tests |
| `./mvnw -B verify` | Run backend unit and integration verification |
| `npm test -- --run` | Run frontend tests (in `apps/ops-console`) |
| `npm run build` | Build the operations console (in `apps/ops-console`) |

## Project structure

```
services/            # order / inventory / payment / fulfillment / shipping Spring Boot modules
apps/ops-console/    # React + TypeScript operations console
contracts/           # JSON Schema events plus the generated-code grpc-contracts Maven module
infra/               # Docker Compose, Kubernetes (Kustomize), Terraform (AWS reference), Keycloak realm
tests/               # failure-scenario scripts and k6 load tests
scripts/             # smoke, seed, demo, kind-deploy, verify-all, audit-repo
docs/                # architecture, events, KPIs, testing, security, runbook, demo, limitations
.github/workflows/   # CI, CodeQL, release, Terraform checks
```

## Known limitations

- Payment is a deterministic simulator, not a real gateway.
- Kafka delivery is at least once; the project never claims exactly-once.
- Local Kafka and Redis are single-node; Postgres is one instance with a database per service.
- Shipping uses a local deterministic carrier/tracking allocator, not a real carrier API.
- Kubernetes and Terraform are deployment references — validated, but not applied to a real cloud.
- Some admin operations (refunds, inventory adjustments) are API-only, with no console screen yet.
- Grafana and distributed-trace screenshots require a locally running observability stack.

Full list: [`docs/KNOWN_LIMITATIONS.md`](docs/KNOWN_LIMITATIONS.md).

## Future improvements

- Console screens for refunds and inventory adjustments.
- Fleet-wide dead-letter and outbox visibility aggregated across all services.
- Production identity federation beyond the local Keycloak realm.
- Multi-region or high-availability infrastructure.
- A live hosted demo with sanitized observability evidence.

## License

FlowShip preserves the original FulfillOps copyright notice, attribution, and terms. Released under
the original [MIT License](LICENSE).
