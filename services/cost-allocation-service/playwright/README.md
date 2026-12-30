# Cost allocation Playwright tests

These tests exercise the `/api/cost/v2` REST API using Playwright's request fixtures. No browser installation is needed.

Start a dedicated cost allocation service instance with an in-memory database before running the tests. From the repository root, with Maven available, run the following in PowerShell.

```powershell
mvn -f services/cost-allocation-service/pom.xml spring-boot:run `
  '-Dspring-boot.run.arguments=--server.port=8082 --eureka.client.enabled=false --spring.kafka.admin.auto-create=false --spring.rabbitmq.dynamic=false --management.health.kafka.enabled=false --management.health.rabbit.enabled=false'
```

In a second terminal, from this directory run

```powershell
npm ci
npm test
```

The default URL is `http://127.0.0.1:8082`. Set `COST_ALLOCATION_BASE_URL` to use another instance. Run `npm run test:report` to view the HTML report.

Tests create cost records, a cost center and a temporary rule. The rule is disabled after the split test. Use a disposable instance because the API does not expose deletion for these records.
