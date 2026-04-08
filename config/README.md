# Configuration

Runtime configuration lives with each service (`src/main/resources/application.yml`)
and is overridden per environment through environment variables, which is what
`infra/docker/docker-compose.yml` does.

| Variable | Used by | Default | Purpose |
|---|---|---|---|
| `SERVER_PORT` | all services | per-service (8080–8086) | HTTP port |
| `SPRING_KAFKA_BOOTSTRAP_SERVERS` | all except gateway | `localhost:9092` | Kafka brokers |
| `SPRING_DATA_REDIS_HOST` | fraud-service | `localhost` | Redis host for the sliding window and behaviour store |
| `SPRING_DATASOURCE_URL` | audit-service | `jdbc:postgresql://localhost:5432/fraudflux_audit` | CQRS read model |
| `SPRING_DATASOURCE_USERNAME` / `_PASSWORD` | audit-service | `fraudflux` / `fraudflux123` | Database credentials |
| `TRANSACTION_SERVICE_URI` | api-gateway | `http://localhost:8081` | Write-path route target |
| `AUDIT_SERVICE_URI` | api-gateway | `http://localhost:8085` | Read-path route target |
| `AUDIT_SERVICE_WS_URI` | api-gateway | `ws://localhost:8085` | WebSocket route target |

Defaults are tuned for running services directly on a developer machine
(`mvn spring-boot:run`); Compose supplies the container-network values.

The demo credentials above are intentionally committed — this stack is a local
demonstration environment. A real deployment would source them from a secret
manager and never from a compose file.
