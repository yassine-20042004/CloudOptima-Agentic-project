# CloudOptima Agentic

**Intelligent Multi-Cloud Cost Optimization & Autonomous FinOps Governance Platform**

CloudOptima Agentic is a **Spring Boot / Spring Cloud** microservices platform powered by **Apache Kafka**, **RabbitMQ**, and an **Autonomous AI Agent Committee (Agentic FinOps)** featuring constitutional separation of powers, human-in-the-loop (HITL) approvals, dry-run simulation, and SHA-256 hash-chained immutable auditing.

---

## Architecture Overview

```text
                       ┌──────────────────────────────────────┐
                       │    API Gateway + Web Console (:8080) │
                       └──────────────────┬───────────────────┘
                                          │  (Service Discovery: Eureka :8761)
         ┌────────────────────┬───────────┴──────────┬────────────────────┐
         ▼                    ▼                      ▼                    ▼
┌─────────────────┐  ┌──────────────────┐  ┌──────────────────┐  ┌─────────────────────┐
│ingestion-service│  │ cost-allocation  │  │analytics-service │  │ agent-orchestrator  │
│     (:8081)     │  │  service (:8082) │  │     (:8083)      │  │       (:8084)       │
│  AWS / Azure    │  │ Tagging & Budgets│  │ IF/VAE & GBM-LSTM│  │ Telemetry/Analysis/ │
│  Normalization  │  │   Waste Score    │  │   Rightsizing    │  │ Execution Committee │
└────────┬────────┘  └────────▲─────────┘  └────────▲─────────┘  └──────────▲──────────┘
         │                    │                     │                       │
         └────── Kafka ───────┴─────────────────────┴───────────────────────┘
                 + RabbitMQ (Command Queues, ChatOps Approvals & DLQs)
```

### Modules & Ports

| Module | Path | Role | Port |
| --- | --- | --- | --- |
| **Eureka Server** | `infrastructure/eureka-server` | Netflix Eureka Service Discovery | `8761` |
| **API Gateway** | `infrastructure/api-gateway` | Spring Cloud Gateway + Unified FinOps Web Console | `8080` |
| **Ingestion Service** | `services/ingestion-service` | AWS/Azure billing & metrics collection, canonical normalization, SHA-256 idempotency & checkpointing (`EF-ING`) | `8081` |
| **Cost Allocation Service** | `services/cost-allocation-service` | Intelligent tagging rules, team/cost-center imputation, monthly budgets & waste score | `8082` |
| **Analytics Service** | `services/analytics-service` | Real-time anomaly detection (Isolation Forest / VAE), 24h forecasting (GBM-LSTM), orphan detection & rightsizing (`EF-ANA`) | `8083` |
| **Agent Orchestrator** | `services/agent-orchestrator` | Agentic FinOps Committee (`TelemetryAgent`, `AnalysisAgent`, `ExecutionAgent`), HMAC-SHA256 consensus, YAML policy engine, dry-run mode & immutable audit log (`EF-AGC`) | `8084` |

---

## Tech Stack

- **Language & Frameworks:** Java 17, Spring Boot `3.2.5`, Spring Cloud `2023.0.1`
- **Event Streaming:** Apache Kafka (`spring-kafka`)
- **Task Queues & DLQ:** RabbitMQ / AMQP (`spring-boot-starter-amqp`) with Dead-Letter Exchange (`cloudoptima.dlx`)
- **Persistence:** Spring Data JPA — H2 in-memory (default dev mode) & PostgreSQL 16 (`postgres` profile)
- **API Documentation:** OpenAPI 3.1 / Swagger UI (`springdoc-openapi-starter-webmvc-ui`)
- **Container Infrastructure:** Docker Compose (`docker-compose.yml`)

---

## Quick Start (Run Everything in One Command)

Scripts are provided at the repository root to build and launch all 6 Spring Boot applications cleanly on Windows:

### 1. Local Mode (H2 In-Memory, No Docker Required)
```powershell
.\run-all.ps1
```
*(Or double-click `run-all.bat` in Windows Explorer.)*

### 2. Full Mode (With Kafka, RabbitMQ & PostgreSQL via Docker)
```powershell
.\run-all.ps1 -WithDocker
```

### Script Options
- `.\run-all.ps1 -SkipBuild` — Skip `mvn package` and launch existing JARs directly.
- `.\run-all.ps1 -SeparateWindows` — Open a dedicated console window per microservice instead of writing to `logs/`.
- `.\stop-all.ps1` — Stop all tracked CloudOptima Java services.
- `.\stop-all.ps1 -WithDocker` — Stop all Java services and shut down Docker Compose containers.

---

## Manual Startup in IntelliJ IDEA

1. Open the root `pom.xml` as a Maven project and click **Reload All Maven Projects**.
2. *(Optional)* Start Kafka, Kafka UI, RabbitMQ, and PostgreSQL:
   ```bash
   docker compose up -d
   ```
3. Run the Spring Boot main classes in order:
   1. `EurekaServerApplication` (`8761`)
   2. `IngestionServiceApplication` (`8081`)
   3. `CostAllocationServiceApplication` (`8082`)
   4. `AnalyticsServiceApplication` (`8083`)
   5. `AgentOrchestratorApplication` (`8084`)
   6. `ApiGatewayApplication` (`8080`)
4. To enable PostgreSQL and auto-start Kafka/RabbitMQ listeners, pass `-Dspring.profiles.active=postgres` on the 4 core services (or `-DKAFKA_AUTO_STARTUP=true -DRABBITMQ_AUTO_STARTUP=true` with H2).

---

## Web UI, Dashboards & Endpoints

| Interface | URL |
| --- | --- |
| **Unified FinOps Web Console** | http://localhost:8080/ |
| **Eureka Service Registry** | http://localhost:8761/ |
| **Ingestion Swagger UI** | http://localhost:8081/api/ingestion/swagger-ui.html |
| **Cost Allocation Swagger UI** | http://localhost:8082/api/cost/swagger-ui.html |
| **Analytics Swagger UI** | http://localhost:8083/api/analytics/swagger-ui.html |
| **Agent Orchestrator Swagger UI** | http://localhost:8084/api/agent/swagger-ui.html |
| **Kafka UI** *(Docker mode)* | http://localhost:8090/ |
| **RabbitMQ Management** *(Docker mode)* | http://localhost:15672/ (`guest` / `guest`) |

### Key REST Endpoints (via API Gateway `:8080`)
- **Ingestion:** `POST /api/ingestion/collect`, `POST /api/ingestion/collect/raw`, `GET /api/ingestion/records`, `GET /api/ingestion/summary`
- **Cost Allocation:** `GET /api/cost/breakdown/teams`, `POST /api/cost/rules`, `POST /api/cost/budgets`, `POST /api/cost/recalculate/{team}`
- **Analytics:** `POST /api/analytics/analyze`, `GET /api/analytics/anomalies`, `POST /api/analytics/forecast/{team}`, `GET /api/analytics/orphans`, `GET /api/analytics/recommendations`
- **Agent Committee:** `POST /api/agent/propose`, `POST /api/agent/simulate`, `POST /api/agent/sessions/{correlationId}/approve`, `POST /api/agent/sessions/{correlationId}/reject`, `GET /api/agent/audit-logs`, `POST /api/agent/policies`

---

## Messaging Topology (Kafka & RabbitMQ)

- **Apache Kafka Topics:**
  - `cloudoptima.billing.normalized`, `cloudoptima.metrics.raw`
  - `cloudoptima.cost.allocated`
  - `cloudoptima.anomalies.detected`
  - `cloudoptima.agents.telemetry-signals`, `cloudoptima.agents.proposals`, `cloudoptima.agents.decisions`, `cloudoptima.audit.events`
- **RabbitMQ Exchange & Queues (`cloudoptima.commands.exchange` + DLX `cloudoptima.dlx`):**
  - `ingestion.collect.queue` &rarr; `ingestion.collect.dlq`
  - `cost.recalculate.queue` &rarr; `cost.recalculate.dlq`
  - `analytics.forecast.queue` &rarr; `analytics.forecast.dlq`
  - `agent.approval.queue` &rarr; `agent.approval.dlq`
  - `agent.notification.queue` &rarr; `agent.notification.dlq`

---

## Project Structure

```text
cloudoptima-agentic/
├── pom.xml                        # Root Maven POM (Spring Boot 3.2.5 / Cloud 2023.0.1)
├── docker-compose.yml             # Kafka, Zookeeper, Kafka UI, RabbitMQ, PostgreSQL
├── run-all.ps1 / run-all.bat      # Full project build & startup script
├── stop-all.ps1 / stop-all.bat    # Clean shutdown script
├── RAPPORT_ARCHITECTURE.md        # Detailed technical architecture report (FR)
├── infrastructure/
│   ├── eureka-server/
│   ├── api-gateway/               # Gateway routes + static FinOps dashboard UI
│   └── postgres-init/
└── services/
    ├── ingestion-service/
    ├── cost-allocation-service/
    ├── analytics-service/
    └── agent-orchestrator/
```

For full technical specifications and module details, see [RAPPORT_ARCHITECTURE.md](RAPPORT_ARCHITECTURE.md).
