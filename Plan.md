You are a senior backend + frontend architect.

Your task is to design and implement a **production-grade, full-stack, real-time fraud detection system** using a **monorepo architecture**, event-driven microservices, and a reactive frontend.

Follow ALL instructions strictly. Do not skip any requirement.

---

# 🚀 1. SYSTEM OVERVIEW

Build a **real-time fraud detection & decision system** where:

* Users submit transactions via frontend
* System processes them asynchronously via Kafka
* Fraud is detected using **stateful + temporal logic**
* Risk score is computed
* Decision is made
* Frontend receives updates **in near real-time**

---

# 🔥 2. UNIQUE DESIGN CONSTRAINTS (VERY IMPORTANT)

This system MUST NOT be a typical CRUD + Kafka pipeline.

You MUST implement these unique patterns:

---

## ✅ 2.1 Temporal Behavior Engine (RARE 🔥)

Fraud detection must NOT rely only on static rules.

Instead:

* Implement **time-based behavioral analysis**
* Example:

  * Detect burst activity (5 txns in 10 sec)
  * Detect sudden pattern change (India → US)

👉 This introduces **stateful streaming logic**

---

## ✅ 2.2 Event Replay Capability (Advanced)

* Store all events in Audit Service
* Allow system to:

  * Replay events from Kafka
  * Recompute fraud decisions

👉 This simulates real fintech debugging systems

---

## ✅ 2.3 Dual Read Model (CQRS-lite)

Separate:

* **Write flow** → Kafka pipeline
* **Read flow** → Audit DB

Frontend MUST read from Audit Service (not processing services)

---

## ✅ 2.4 Eventually Consistent UI (Important)

Frontend must:

* Handle async updates
* Show:

  * PENDING → APPROVED/REJECTED transitions

---

## ✅ 2.5 Real-Time Push + Poll Hybrid (UNIQUE)

Frontend should support BOTH:

* Polling (fallback)
* WebSocket push updates

---

# 🧱 3. MONOREPO STRUCTURE (STRICT)

fraud-detection-system/
│
├── services/
│   ├── transaction-service/
│   ├── fraud-service/
│   ├── risk-service/
│   ├── decision-service/
│   ├── notification-service/
│   ├── audit-service/
│   └── api-gateway/
│
├── libs/
│   └── common-lib/
│
├── frontend/
│   └── fraud-dashboard/   (Angular app)
│
├── infra/
│   ├── docker/
│   │   └── docker-compose.yml
│   └── scripts/
│
├── config/
└── README.md

---

# ⚙️ 4. TECHNOLOGY STACK

Backend:

* Java 17
* Spring Boot
* Spring Kafka
* PostgreSQL
* Redis

Frontend:

* Angular (MANDATORY)

Gateway:

* Spring Cloud Gateway

Infra:

* Docker Compose

---

# 🔌 5. FRONTEND REQUIREMENTS (CRITICAL)

---

## 5.1 Features

### 1. Transaction Submission UI

* Form:

  * userId
  * amount
  * location

---

### 2. Transaction Status Dashboard

Display:

* transactionId
* status (PENDING / APPROVED / REJECTED)
* riskScore
* fraud flags

---

### 3. Real-Time Updates

Implement:

#### Option A (Polling)

* Call:
  GET /api/v1/transactions/{id}

#### Option B (WebSocket) 🔥

* Push updates from backend

---

## 5.2 UI Behavior

* Immediately show PENDING
* Update automatically when processed

---

# 🌐 6. API GATEWAY

Use Spring Cloud Gateway.

Responsibilities:

* Route FE → services
* Expose:

  * POST /transactions
  * GET /transactions/{id}

NO frontend direct service calls allowed.

---

# ⚡ 7. BACKEND FLOW (STRICT)

Client → API Gateway → Transaction Service → Kafka → Fraud → Kafka → Risk → Kafka → Decision → Kafka → Audit

Frontend reads ONLY from Audit Service.

---

# 🧠 8. FRAUD ENGINE (ADVANCED LOGIC)

Implement:

---

## 8.1 Sliding Window (Redis)

Key:
user:{userId}:transactions

Logic:

* Store timestamps
* Remove >10 sec old
* Count

---

## 8.2 Behavior Drift Detection (UNIQUE 🔥)

* Track last location
* If sudden change → flag anomaly

---

## 8.3 Composite Risk Signal

Combine:

* velocity
* amount
* location

---

# 📊 9. CQRS-STYLE READ MODEL

Audit Service MUST:

* Store:

  * transactionId
  * status
  * riskScore
  * flags

Provide API:
GET /api/v1/transactions/{id}

---

# 🔁 10. EVENT REPLAY (ADVANCED)

Audit service must allow:

* Reprocessing historical events
* Recalculate fraud scores

---

# 🔐 11. RELIABILITY

* Retry + DLQ
* Idempotency (transactionId)
* No data loss

---

# 🐳 12. DOCKER SETUP

Must include:

* Kafka
* Zookeeper
* Redis
* PostgreSQL
* All services
* API Gateway
* Frontend

---

# 🧪 13. TESTING

* Unit tests (fraud + scoring)
* Integration (Kafka pipeline)
* UI test (basic)

---

# 📦 14. DELIVERABLES

* Full backend code
* Angular frontend
* Docker setup
* README
* API docs

---

# 🚀 15. EXECUTION ORDER

1. Monorepo structure
2. common-lib
3. docker-compose
4. transaction-service
5. fraud-service (with Redis)
6. risk-service
7. decision-service
8. audit-service (with APIs)
9. API Gateway
10. frontend (Angular)
11. WebSocket (optional)
12. retry + DLQ

---

# ⚠️ 16. HARD CONSTRAINTS

* No monolith
* No direct service-to-service REST
* Kafka ONLY for communication
* Frontend MUST go through API Gateway
* Must support async UI updates

---

Now begin implementation.

Start with:

1. Monorepo setup
2. Root build config
3. common-lib
4. docker-compose
