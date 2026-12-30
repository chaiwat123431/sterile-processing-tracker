# Sterile Processing Tracker

Tracks surgical instrument sets through reprocessing and finds every affected
set when a sterilizer load fails.

This is an educational project, not certified medical software. It must never
contain patient data.

The project is at the setup stage. The planned behaviour is described in
[docs/design.md](docs/design.md).

## Run locally

Needs Java 21, Node.js 22 and Docker.

```sh
docker compose up -d
cd backend && ./mvnw spring-boot:run     # http://localhost:8080/actuator/health
cd frontend && npm ci && npm run dev     # http://localhost:5173
```

Run the backend and the frontend in separate terminals, each from the
repository root.

## Test

```sh
cd backend && ./mvnw verify              # needs Docker for Testcontainers
cd frontend && npm run lint && npm test
```
