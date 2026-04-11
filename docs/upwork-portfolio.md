# FraudFlux — Upwork Portfolio Entry

Copy-paste ready listing copy for the FraudFlux project, plus the long-form
sections that do the selling once a client clicks through.

---

## 1. Title

**Primary (recommended, 68 chars)**

> Real-Time Fraud Detection Platform — Java, Spring Boot, Kafka & Angular

Alternatives, depending on the client you are fishing for:

| Angle | Title |
|---|---|
| Fintech buyer | Real-Time Payment Fraud Detection System (Kafka Microservices) |
| Architecture buyer | Event-Driven Microservices Platform — Kafka, CQRS, Event Replay |
| Full-stack buyer | Fraud Detection Microservices + Live Angular Dashboard (Dockerized) |

---

## 2. Project description (200 characters)

**Use this one — 192 characters:**

> Event-driven fraud detection platform: 7 Spring Boot microservices score payments on Kafka in real time. Redis velocity + location rules, CQRS read model, event replay, live Angular dashboard.

Backup — 198 characters:

> Real-time payment fraud detection on Java 17, Spring Boot and Kafka: 7 microservices, Redis velocity rules, CQRS read model, event replay, and a live Angular dashboard. Dockerized, tested, CI-ready.

---

## 3. Skills / tags

Pick the 5–10 Upwork allows, in this priority order:

`Java` · `Spring Boot` · `Apache Kafka` · `Microservices` ·
`Event-Driven Architecture` · `Redis` · `PostgreSQL` · `Angular` ·
`Docker` · `REST API` · `WebSocket` · `CQRS` · `Fraud Detection` ·
`System Architecture` · `CI/CD`

Secondary tags if there is room: `Testcontainers`, `JUnit`, `Spring Cloud Gateway`,
`TypeScript`, `Docker Compose`, `GitHub Actions`, `OpenAPI / Swagger`.

---

## 4. Deliverables

What a client receives when this system is built for them:

1. **Seven production-shaped microservices** — API gateway, transaction intake, fraud
   engine, risk scoring, decision, audit/read-model, notification. No service-to-service
   REST; every hop is a Kafka event.
2. **Stateful fraud engine** — velocity detection over a Redis sliding window and
   location-drift detection against the last known country per user, with a composite
   0–100 risk score and a configurable rejection threshold.
3. **CQRS read model** — a PostgreSQL projection the UI reads, fully decoupled from the
   processing path, plus an append-only event log that is the system of record.
4. **Event replay** — re-publish any historical transaction so it is re-scored against
   current rules, with the outcome visible live.
5. **Live Angular 17 dashboard** — WebSocket push with polling fallback and reconnect
   backoff; transactions move PENDING → APPROVED/REJECTED in front of the user.
6. **Reliability layer** — idempotency guards, `acks=all` idempotent producers, retry
   budgets, and per-topic dead letter queues with failure headers.
7. **One-command environment** — a multi-target Dockerfile, a Docker Compose stack with
   health-gated startup, and start / stop / smoke-test scripts.
8. **Test suite and CI** — unit tests, Testcontainers integration tests against real
   Kafka and Redis, frontend specs, and a GitHub Actions pipeline that runs all three
   and builds every image.
9. **Documentation** — architecture README, OpenAPI specs on the write and read paths,
   and a full environment-variable reference.

---

## 5. Long-form sections (the part that converts)

### The problem

Payment fraud is rarely visible in a single transaction. A ₹9,000 charge is
unremarkable; five of them in ten seconds is not. A purchase from a new country is
unremarkable; the same one minutes after a purchase 7,000 km away is not. Systems that
score each payment in isolation miss exactly the fraud that matters — and systems that
score it synchronously, inside the checkout call, add latency for every legitimate
customer.

FraudFlux addresses both: scoring happens off the request path on an event stream, and
the rules are **temporal** — they judge sequences, not rows.

### How it works

```
Angular dashboard ──▶ API Gateway :8080 ──▶ transaction-service
                            ▲                       │  [transaction-events]
                            │                       ▼
                            │                 fraud-service ◀── Redis (sliding window,
                            │                       │              last known location)
                            │                       ▼  [fraud-results]
                            │                  risk-service
                            │                       ▼  [risk-results]
                            │                decision-service
                            │              ┌────────┴────────┐
                            │              ▼                 ▼
                            └────── audit-service      notification-service
                              WebSocket push  │
                                              └── PostgreSQL (read model + event log)
```

The client submits a transaction and gets `202 Accepted` immediately. Everything after
that is asynchronous, observable, and replayable.

### What makes it more than a CRUD-over-Kafka demo

- **Temporal behaviour engine.** A Redis sorted set per user holds transaction
  timestamps; entries outside the 10-second window are evicted on write, and five
  survivors raise a velocity breach. The last known location carries a 24-hour TTL, so
  an India → US jump raises a location anomaly.
- **Composite scoring, no single-signal trips.** Velocity, amount and location are
  weighted into one 0–100 score. Amount is scored on a ramp rather than a cliff, so
  magnitude genuinely decides: a very large payment from an unseen country is rejected
  on its own, while a marginally-over-threshold one from that same country is not.
- **Event replay as a first-class feature.** Rules change. Replay re-runs history
  against the new rules and shows the re-decision live — the audit trail is not just
  storage, it is executable.
- **Failure is designed for, not hoped against.** Duplicate delivery, lost messages,
  poison pills, failed processing, out-of-order events, bad input and startup races each
  have a named mechanism behind them.

### Reliability at a glance

| Concern | Mechanism |
|---|---|
| Duplicate delivery | Redis `SETNX` claim per transaction, released on failure so genuine retries still run |
| Lost messages | `acks=all` and idempotent producers everywhere |
| Poison pills | Error-handling deserializer; failures bypass the retry budget and go straight to the DLQ |
| Failed processing | 3 retries, then `<topic>.dlq` with failure headers |
| Out-of-order events | Settled transactions ignore late in-flight events; only a replay moves them |
| Bad input | Bean Validation at the edge — 400 with per-field messages, never a poison pill |
| Startup races | Health-gated Compose dependencies plus `/actuator/health` on every service |

### Tech stack

**Backend** — Java 17, Spring Boot 3.2, Spring Cloud Gateway, Apache Kafka, Redis,
PostgreSQL, Maven multi-module.
**Frontend** — Angular 17 standalone components, TypeScript, RxJS, WebSocket.
**Infrastructure** — Docker, Docker Compose, GitHub Actions, Testcontainers, OpenAPI.

### What this demonstrates about how I work

- Distributed-systems judgement, not just framework familiarity: idempotency, ordering,
  retries and dead-lettering are handled explicitly.
- Tests that assert behaviour against **real** Kafka and Redis containers, not mocks.
- Documentation and a one-command startup, because a system nobody else can run is not
  finished.
- Honest scope: the known-limitations section names every deliberate shortcut rather
  than hiding it.

---

## 6. Suggested media order

1. Dashboard screenshot with a mix of APPROVED and REJECTED rows.
2. The architecture diagram above.
3. A short screen capture: submit → PENDING → REJECTED landing over WebSocket.
4. The velocity burst from the smoke test — five rapid transactions tripping the rule.
5. The CI run, all suites green.
