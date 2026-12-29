# Agent Orchestrator — Karate API Test Suite

This folder contains the Karate (`karate-junit5` `1.5.0`) configuration, feature suites, and helper script for `agent-orchestrator`.

## Folder Contents

- `karate-config.js` — Base URL resolution (`-Dkarate.baseUrl` or embedded `@LocalServerPort`, defaulting to `http://localhost:8084`) and HTTP timeouts.
- `features/committee-deliberation.feature` — Health, seeded FinOps policies, 4-round committee deliberation, comment round, HITL approval, conflict handling (`409`), and SHA-256 audit chain checks.
- `features/committee-policies-and-modes.feature` — `AUTONOMOUS`, `SUPERVISED`, `SIMULATION`, YAML policy vetoes, policy CRUD, rejection workflow, and `404`/`400` error contracts.
- `run-karate.ps1` — Helper script to run the Karate test suite against either an embedded Spring Boot test instance or a live server.

The JUnit 5 entry point lives in `../src/test/java/com/cloudoptima/agent/CommitteeKarateTest.java` and `../pom.xml` maps this `test/` directory as a Maven `<testResource>`.

## How to Run

```powershell
# Run all Karate tests (embedded Spring Boot server, no Kafka/RabbitMQ needed)
.\services\agent-orchestrator\test\run-karate.ps1

# Run a single feature file
.\services\agent-orchestrator\test\run-karate.ps1 -Feature committee-deliberation.feature

# Run against an already-running agent-orchestrator (:8084) or API Gateway (:8080)
.\services\agent-orchestrator\test\run-karate.ps1 -BaseUrl http://localhost:8084
```

HTML reports are generated after each run at `../target/karate-reports/karate-summary.html`.
