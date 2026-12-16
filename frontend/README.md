# CloudOptima dashboard

A lightweight Angular dashboard for the cost allocation service.

## Run locally

To launch the backend with the 30-day sample dataset, run this from the repository root:

```bash
mvn -pl services/cost-allocation-service -am spring-boot:run -Dspring-boot.run.profiles=demo
```

Then run the Angular dashboard from this folder:

```bash
npm install
npm start
```

Open `http://localhost:4200`. During local development, Angular proxies `/api` requests to the API gateway at `http://localhost:8090`, which routes to the cost allocation service through Eureka. Start Eureka, the cost allocation service, and the API gateway before opening the dashboard. The dashboard reads allocations from `GET /api/cost/allocations` and budgets from `GET /api/cost/budgets`; it builds its charts from those responses.

The demo profile creates a 30-day sample dataset only when the allocation database is empty. Swagger can add records through `POST http://localhost:8090/api/cost/allocate`; refresh the dashboard or wait for its 15-second refresh. Restarting an in-memory H2 database starts with a fresh demo dataset.
