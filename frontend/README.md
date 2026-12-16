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

Open `http://localhost:4200`. During local development, Angular proxies `/api` requests directly to the cost allocation service on `http://localhost:8084`, avoiding browser CORS restrictions and API gateway/Eureka routing. Start the cost allocation service before opening the dashboard. To use a different API host, set `window.CLOUDOPTIMA_API_URL` before the Angular bundle loads (for example, `http://localhost:8090/api/cost` to route through the API gateway).

The demo profile creates sample data only when the database has no existing cost centers. Restarting an in-memory H2 database starts with a fresh demo dataset.
