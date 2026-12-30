# Sterile Processing Tracker

## Context
I'm Chai, a computer science student. I'm building this portfolio project to
learn traceability in sterile processing. I must be able to explain every
design decision myself. Keep the code clean, readable and not over-engineered.

This is an educational project, not certified medical software. Never claim
compliance. Never store patient data: use fictional case references only.

## What it does
Tracks surgical instrument sets through reprocessing, keeps a full history, and
finds every affected set when a sterilizer load fails.

### Workflow
DECONTAMINATION -> WASHING -> INSPECTION -> STERILIZATION -> STORAGE -> IN_USE
-> back to DECONTAMINATION, which starts a new reprocessing round.
QUARANTINE is for recalled sets. Only a supervisor can send them back to
DECONTAMINATION.

### Washer loads
- Sets are scanned into a load for one machine, then the load is started. Only
  one started load per machine at a time.
- The washer sends a JSON cycle record. Its format is documented in
  `docs/cycle-record.md` of github.com/chaiwat123431/washer-disinfector-controller.
- A record is matched to the started load by machineId and time. An older record
  must never match a newer load. Unmatched records are stored and shown.
- PASS moves the sets to INSPECTION, FAIL sends them back to DECONTAMINATION.
- Same cycleId and same content: no change. Same cycleId, different content: 409.
- Only allowed programs count as evidence. "Demo" is refused. Records without a
  start time are refused, because their cycleId is not unique.

### Sterilizer loads and recall
- A sterilizer load has a cycle result (PASS or FAIL) and a biological indicator
  result (PENDING, PASS or FAIL) that can arrive much later.
- After a cycle PASS, sets go to STORAGE while the indicator is still pending.
- If the indicator fails, the load is recalled. Look only at the reprocessing
  round that used that load:
  - set in STORAGE: move to QUARANTINE
  - set IN_USE or already used: report it with its case reference
- The recall report shows each set, where it is now and where it was used.

### Audit and roles
- Every change writes an append-only audit event: who, what, when, before, after.
- Roles: TECHNICIAN and SUPERVISOR. Only a supervisor records indicator results
  and releases quarantine. Washers use an API key.

## Architecture
- `backend/`: Java 21, Spring Boot, Maven, PostgreSQL, Flyway. One application,
  packages by feature. Transitions are checked in one place. Optimistic locking.
- `frontend/`: React, TypeScript, Vite. Scan input works with a keyboard or USB
  scanner.
- `docs/`: design.md with short decision records, api.md.
- `docker-compose.yml` for local development.
- Tests: JUnit, and Testcontainers with a real PostgreSQL. GitHub Actions CI.

## Git workflow
- Never commit directly to main, except the initial commit.
- One branch and one PR per step, created from an up-to-date main.
- Branch names: type/short-description, lowercase, hyphens, 2-4 words.
  Types: feat, fix, docs, test, chore, ci.
- Never use "day 1" or "step 2" in branch, commit or PR titles.
- Conventional commit messages. Merge only when build, tests and CI checks pass.
  Squash merge, then delete the branch.

## Working rules
- Everything in the repo is in English.
- Never mention a company or job posting in code, docs, commits or PRs.
- Never commit secrets. Mark values we chose ourselves as assumptions.
- Comments must be natural and rare: explain why, not what.
