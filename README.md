# Sterile Processing Tracker

Tracks surgical instrument sets through reprocessing and finds every affected
set when a sterilizer load fails.

This is an educational project, not certified medical software. It must never
contain patient data.

Work in progress. The planned behaviour is described in
[docs/design.md](docs/design.md), the endpoints in [docs/api.md](docs/api.md).

## Run locally

Needs Java 21, Node.js 22 and Docker. Run the backend and the frontend in separate
terminals, each from the repository root:

```sh
docker compose up -d
cd backend && DEMO_PASSWORD=... ./mvnw spring-boot:run -Dspring-boot.run.profiles=demo
```

```sh
cd frontend && npm ci && npm run dev
```

Then open http://localhost:5173 and log in as `demo-technician` or
`demo-supervisor`, both with the password you chose. The `demo` profile also
creates invented sets and plays the washer `WD-DEMO-01`, which finishes a started
load after a few seconds.

Without the profile there are no users and no data:

```sh
cd backend && ./mvnw spring-boot:run     # http://localhost:8080/actuator/health
```

## Test

```sh
cd backend && ./mvnw verify              # needs Docker for Testcontainers
cd frontend && npm run lint && npm test
```

The end-to-end test plays the full story in a browser, from registering a set to
the recall report. It starts both servers if they are not running, and adds a set
and two loads to the local database:

```sh
docker compose up -d
cd frontend && npx playwright install chromium
DEMO_PASSWORD=... npm run e2e
```

## Public demo

[deploy/README.md](deploy/README.md) describes how the public demo is deployed, updated
and removed.
