# Sterile Processing Tracker

Tracks surgical instrument sets through reprocessing and finds every affected
set when a sterilizer load fails.

This is an educational project, not certified medical software. It must never
contain patient data.

Work in progress. The planned behaviour is described in
[docs/design.md](docs/design.md), the endpoints so far in
[docs/api.md](docs/api.md).

## Run locally

Needs Java 21, Node.js 22 and Docker.

```sh
docker compose up -d
cd backend && ./mvnw spring-boot:run     # http://localhost:8080/actuator/health
cd frontend && npm ci && npm run dev     # http://localhost:5173
```

Run the backend and the frontend in separate terminals, each from the
repository root.

### Demo users

A normal start creates no users. The `demo` profile adds `demo-technician` and
`demo-supervisor`, both with the password you choose:

```sh
cd backend && DEMO_PASSWORD=... ./mvnw spring-boot:run -Dspring-boot.run.profiles=demo
```

## Test

```sh
cd backend && ./mvnw verify              # needs Docker for Testcontainers
cd frontend && npm run lint && npm test
```
