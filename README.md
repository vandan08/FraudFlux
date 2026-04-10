# FraudFlux — Real-Time Fraud Detection System

An event-driven microservices platform that scores payment transactions for fraud in
real time: **Java 17 · Spring Boot 3.2 · Apache Kafka · Redis · PostgreSQL · Angular 17**.

Seven services communicate exclusively over Kafka — no service-to-service REST — with a
CQRS read model, a temporal (stateful) fraud engine, dead letter queues, and a dashboard
that updates over WebSocket.

```
                    ┌──────────────────────────────────────────────┐
   Angular 17       │            API Gateway  :8080                │
   dashboard  ─────▶│  POST /api/v1/transactions ──▶ write path    │
     :4200          │  GET  /api/v1/transactions ──▶ read path     │
       ▲            │  WS   /ws/transactions     ──▶ push updates  │
       │            └───────────┬──────────────────────┬───────────┘
       │                        │                      │
       │             transaction-service :8081         │
       │                        │ produces             │
       │                [transaction-events]           │
       │                        ▼                      │
       │              fraud-service :8082  ◀── Redis (sliding window + last location)
       │                        │ [fraud-results]      │
       │                        ▼                      │
       │               risk-service :8083              │
       │                        │ [risk-results]       │
       │                        ▼                      │
       │             decision-service :8084            │
       │                        │ [decision-results]   │
       │            ┌───────────┴───────────┐          │
       │            ▼                       ▼          │
       │   notification-service     audit-service :8085 ─┘
       │          :8086              │ PostgreSQL (CQRS read model + event log)
       └─────────────────────────────┘ WebSocket push
```

Every consumer retries three times and then routes the record to `<topic>.dlq`.

---

## Quick start

Requires Docker (and Docker Compose v2). Nothing else — the images build from source.

```bash
git clone https://github.com/vandan08/FraudFlux.git
cd FraudFlux
./infra/scripts/start.sh
```

| Surface | URL |
|---|---|
| Dashboard | http://localhost:4200 |
| API Gateway | http://localhost:8080 |
| Swagger — write path | http://localhost:8081/swagger-ui.html |
| Swagger — read path | http://localhost:8085/swagger-ui.html |

Then exercise the whole pipeline, including a velocity burst and an event replay:

```bash
./infra/scripts/smoke-test.sh
```

Stop everything with `./infra/scripts/stop.sh` (add `--volumes` to drop the database).

### Running without Docker

```bash
mvn clean install -DskipTests
```

Kafka, Redis and PostgreSQL still need to be running — see `infra/docker/docker-compose.yml`.
Then start each service with `mvn spring-boot:run`, and the dashboard with `npm start`.
Service defaults point at `localhost`; Compose overrides them with container hostnames.
See [config/README.md](config/README.md) for every environment variable.

---

## What makes this more than a CRUD-over-Kafka demo

### Temporal behaviour engine (stateful, not rule-static)

Fraud is judged on *sequences*, not single transactions:

- **Velocity** — a Redis sorted set per user holds transaction timestamps; entries older
  than the 10-second window are evicted on write, and 5+ survivors raise `VELOCITY_BREACH`.
  ([VelocityDetector.java](services/fraud-service/src/main/java/com/fraudflux/fraud/engine/VelocityDetector.java))
- **Behaviour drift** — the last known location per user is tracked with a 24h TTL; an
  India to US jump raises `LOCATION_ANOMALY`.
  ([BehaviorDriftDetector.java](services/fraud-service/src/main/java/com/fraudflux/fraud/engine/BehaviorDriftDetector.java))
- **Composite scoring** — velocity (0.4), amount (0.35) and location (0.35) combine into a
  0–100 risk score; 70 or above is rejected. No single signal can cross the bar on its own.
  Amount is scored on a *ramp* rather than a cliff: nothing at or below ₹10,000, half
  strength immediately above it, full strength from ₹100,000 up. So magnitude decides —
  ₹500,000 from an unseen country is rejected without a velocity burst, while ₹10,001 from
  that same country is not.
  ([AmountThresholds.java](libs/common-lib/src/main/java/com/fraudflux/common/constants/AmountThresholds.java))
  ([RiskScoringEngine.java](services/risk-service/src/main/java/com/fraudflux/risk/engine/RiskScoringEngine.java))

### CQRS-lite read model

The write path is the Kafka chain. The read path is the audit service's PostgreSQL
projection. The dashboard never queries a processing service — it reads
`transaction_summary` through the gateway, and the same DTO is pushed over WebSocket, so a
polled response and a pushed update are interchangeable.

### Event replay

`audit_events` is an append-only log of every event with its full payload — the system of
record. `POST /api/v1/replay/{id}` deserializes the original `TRANSACTION_CREATED` payload
and republishes it onto `transaction-events`, so fraud, risk and decision all recompute
against current rules. The replayed record carries an `X-Replay` header, which is what lets
it past the idempotency guard; the read model resets to `PENDING` and the dashboard shows
the re-decision live.
([ReplayService.java](services/audit-service/src/main/java/com/fraudflux/audit/service/ReplayService.java))

### Reliability

| Concern | Implementation |
|---|---|
| Duplicate delivery | Redis `SETNX` claim per `transactionId` in the fraud service; the claim is released on failure so genuine retries still run ([IdempotencyGuard.java](services/fraud-service/src/main/java/com/fraudflux/fraud/idempotency/IdempotencyGuard.java)) |
| Lost messages | `acks=all` and `enable.idempotence=true` on every producer |
| Poison pills | Values are read through `ErrorHandlingDeserializer`; deserialization failures skip the retry budget and go straight to the DLQ |
| Failed processing | 3 retries at 1s, then publish to `<topic>.dlq` with failure headers ([KafkaSupport.java](libs/common-lib/src/main/java/com/fraudflux/common/kafka/KafkaSupport.java)) |
| Out-of-order events | A settled (APPROVED/REJECTED) transaction ignores late in-flight events; only a replay moves it again |
| Bad input | Bean Validation at the edge returns 400 with per-field messages instead of admitting a poison pill |
| Startup races | Compose gates every service on Kafka/Redis/Postgres health checks; each service exposes `/actuator/health` |

### Eventually consistent UI

The dashboard shows `PENDING` the moment a transaction is accepted (202), then transitions
to `APPROVED` or `REJECTED` when the decision lands. Updates arrive by **WebSocket push**
with **5-second polling as a fallback**, and reconnect with backoff if the socket drops.

---

## API

### Submit a transaction (write path)

```http
POST http://localhost:8080/api/v1/transactions
Content-Type: application/json

{ "userId": "user-001", "amount": 5000, "location": "India" }
```

- `202 Accepted` — `{ "transactionId": "...", "status": "PENDING", "message": "..." }`
- `400 Bad Request` — `{ "fieldErrors": { "amount": "amount must be greater than zero" } }`

### Read (CQRS read model)

```http
GET http://localhost:8080/api/v1/transactions
GET http://localhost:8080/api/v1/transactions/{id}
```

### Replay

```http
GET  http://localhost:8080/api/v1/replay/{id}
POST http://localhost:8080/api/v1/replay/{id}
```

`GET` returns the full event history; `POST` republishes the transaction for reprocessing.

### WebSocket

```
ws://localhost:8080/ws/transactions
```

OpenAPI specs are generated at `/v3/api-docs` on ports 8081 (write) and 8085 (read).

---

## Kafka topics

| Topic | Partitions | Producer | Consumers |
|---|---|---|---|
| `transaction-events` | 3 | transaction-service, audit (replay) | fraud-service, audit-service |
| `fraud-results` | 3 | fraud-service | risk-service, audit-service |
| `risk-results` | 3 | risk-service | decision-service, audit-service |
| `decision-results` | 3 | decision-service | notification-service, audit-service |
| `*.dlq` | 1 | error handlers | operators |

Records are keyed by `transactionId`, so per-transaction ordering holds across partitions
while consumer groups still scale out.

---

## Testing

```bash
mvn test
mvn verify
```

`mvn test` runs the unit suite (fast, no Docker). `mvn verify` adds the Testcontainers
integration tests against real Kafka and Redis containers. The dashboard suite runs with
`npm run test:ci` from `frontend/fraud-dashboard`.

The integration tests skip themselves when Docker is unreachable from the JVM, so the build
stays green without it. On Windows with Docker Desktop, Testcontainers additionally needs
*Settings → Advanced → "Allow the default Docker socket to be used"*; without it the daemon
rejects non-CLI clients and the tests are skipped rather than run.

- **Unit** — detectors, scoring, idempotency guard, replay service, DLQ topic derivation.
- **Integration** — [`FraudPipelineIT`](services/fraud-service/src/test/java/com/fraudflux/fraud/FraudPipelineIT.java)
  asserts the real thing: high-amount flagging, a velocity burst, location drift, and that
  a duplicate delivery is suppressed while an explicit replay is honoured.
- **Frontend** — service HTTP contracts plus the PENDING to APPROVED transition rendered
  from a WebSocket push.

CI runs all three suites and builds every Docker image on each push
([.github/workflows/ci.yml](.github/workflows/ci.yml)).

---

## Repository layout

```
FraudFlux/
├── services/
│   ├── transaction-service/   (8081) REST edge + Kafka producer + topic declarations
│   ├── fraud-service/         (8082) temporal engine, Redis, idempotency guard
│   ├── risk-service/          (8083) composite risk scoring
│   ├── decision-service/      (8084) approve / reject
│   ├── audit-service/         (8085) CQRS read model, event log, replay, WebSocket
│   ├── notification-service/  (8086) decision fan-out
│   └── api-gateway/           (8080) Spring Cloud Gateway — the only public surface
├── libs/common-lib/                 shared DTOs, events, and Kafka reliability wiring
├── frontend/fraud-dashboard/  (4200) Angular 17 standalone components
├── infra/
│   ├── docker/                      one multi-target Dockerfile + Compose stack
│   └── scripts/                     start / stop / smoke-test
└── config/                          environment variable reference
```

## Known limitations

Deliberate scope choices for a demonstration system, not oversights:

- Schema is managed by Hibernate `ddl-auto: update`; production would use Flyway.
- Credentials are committed in the Compose file — it is a local-only stack.
- The DLQ has no automated redrive; records are inspected and replayed manually.
- Single-broker Kafka with replication factor 1.
