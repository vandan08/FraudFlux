# syntax=docker/dockerfile:1
#
# Single multi-stage, multi-target build for the whole monorepo.
#
# The `build` stage compiles every module exactly once; each service target
# below copies only its own jar out of it. Because all targets share the same
# context and stage, `docker compose build` pays the Maven cost a single time
# and reuses the cached layer for the remaining six services.
#
#   docker build -f infra/docker/Dockerfile --target fraud-service .

FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build

COPY pom.xml .
COPY libs libs
COPY services services

RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp clean package -DskipTests

# ──────────────────────────── Runtime base ────────────────────────────

FROM eclipse-temurin:17-jre-alpine AS runtime
WORKDIR /app
ENV JAVA_OPTS=""
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]

# ──────────────────────────── Service targets ────────────────────────────

FROM runtime AS transaction-service
COPY --from=build /build/services/transaction-service/target/*.jar /app/app.jar
EXPOSE 8081

FROM runtime AS fraud-service
COPY --from=build /build/services/fraud-service/target/*.jar /app/app.jar
EXPOSE 8082

FROM runtime AS risk-service
COPY --from=build /build/services/risk-service/target/*.jar /app/app.jar
EXPOSE 8083

FROM runtime AS decision-service
COPY --from=build /build/services/decision-service/target/*.jar /app/app.jar
EXPOSE 8084

FROM runtime AS audit-service
COPY --from=build /build/services/audit-service/target/*.jar /app/app.jar
EXPOSE 8085

FROM runtime AS notification-service
COPY --from=build /build/services/notification-service/target/*.jar /app/app.jar
EXPOSE 8086

FROM runtime AS api-gateway
COPY --from=build /build/services/api-gateway/target/*.jar /app/app.jar
EXPOSE 8080
