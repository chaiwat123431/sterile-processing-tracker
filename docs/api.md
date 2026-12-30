# API

All bodies are JSON unless noted. Every endpoint needs a login, except
`POST /api/auth/login`, `GET /actuator/health` and the endpoint for
[cycle records](#cycle-records), which needs an API key.

## Sessions and CSRF

Login creates a session, held in an HttpOnly cookie. Every response to a request
without a CSRF token sets the cookie `XSRF-TOKEN`. Send its value in the header
`X-XSRF-TOKEN` with every POST and DELETE, including login and logout. The token changes at
login, so read the cookie again before each request.

## Errors

Errors use the problem detail format (RFC 9457, `application/problem+json`):

```json
{
  "title": "Conflict",
  "status": 409,
  "detail": "A set cannot go from STORAGE to WASHING.",
  "code": "TRANSITION_NOT_ALLOWED"
}
```

Programs should check `code`; `detail` is for people and may change.

| Status | Code | Meaning |
|---|---|---|
| 400 | `BAD_REQUEST` | Invalid input. For invalid fields, `errors` has one message per field. |
| 400 | `REASON_REQUIRED` | This change needs a reason. |
| 401 | `NOT_LOGGED_IN` | No valid session. |
| 401 | `LOGIN_FAILED` | Wrong username or password. |
| 401 | `API_KEY_INVALID` | The API key is missing or wrong. |
| 403 | `CSRF_TOKEN_INVALID` | The CSRF token is missing or wrong. |
| 403 | `FORBIDDEN` | The user's role does not allow this. |
| 403 | `WRONG_MACHINE` | The API key belongs to another machine than the record. |
| 404 | `SET_NOT_FOUND` | No set has this barcode. |
| 404 | `MACHINE_NOT_FOUND` | No machine of the needed type has this id. |
| 404 | `LOAD_NOT_FOUND` | No load has this id. |
| 404 | `SET_NOT_IN_LOAD` | The set is not in this load. |
| 409 | `BARCODE_TAKEN` | The barcode is already registered. |
| 409 | `TRANSITION_NOT_ALLOWED` | The transition is not in the table in [design.md](design.md#allowed-transitions). |
| 409 | `LOAD_REQUIRED` | The transition follows from a washer or sterilizer load and cannot be requested directly. |
| 409 | `MACHINE_ID_TAKEN` | The machine id is already registered. |
| 409 | `SET_NOT_READY` | The set is not in the state that this load needs. |
| 409 | `SET_ALREADY_IN_LOAD` | The set is already in a load. |
| 409 | `LOAD_NOT_OPEN` | The load was already started. |
| 409 | `LOAD_NOT_STARTED` | The load is still open or already finished. |
| 409 | `LOAD_EMPTY` | A load needs at least one set to start. |
| 409 | `MACHINE_BUSY` | The machine already has a started load. |
| 409 | `CYCLE_ID_CONFLICT` | The cycleId was already received with different content. |
| 409 | `STALE_VERSION` | Someone else changed this. Reload it and try again. |
| 422 | `SCHEMA_VERSION_UNKNOWN` | Only `schemaVersion` 1 is supported. |
| 422 | `PROGRAM_NOT_ALLOWED` | The program does not count as evidence. |
| 422 | `START_TIME_MISSING` | The record has no start time. |
| 422 | `RECORD_INCONSISTENT` | The record contradicts itself. |
| 500 | `INTERNAL_ERROR` | Unexpected error. Details are only in the server log. |

Other HTTP errors, such as 404 for an unknown path, use the HTTP status name as
their code.

## Login

| Request | Answer |
|---|---|
| `POST /api/auth/login` | 204. The body is a form (`application/x-www-form-urlencoded`) with `username` and `password`. |
| `POST /api/auth/logout` | 204. Ends the session. |
| `GET /api/auth/me` | 200 with `{"username": "...", "role": "TECHNICIAN"}` |

## Instrument sets

| Request | Role | Answer |
|---|---|---|
| `POST /api/sets` | SUPERVISOR | 201 with the set |
| `GET /api/sets` | any | 200 with all sets, ordered by barcode, without rounds |
| `GET /api/sets/{barcode}` | any | 200 with the set |
| `GET /api/sets/{barcode}/history` | any | 200 with the audit events, oldest first |
| `POST /api/sets/{barcode}/state` | depends on the transition | 200 with the changed set |

### Register a set

```json
{ "barcode": "SET-001", "name": "Basic set" }
```

A barcode has 1 to 40 capital letters, digits or hyphens (*assumption*). A new
set starts in DECONTAMINATION with round 1.

A set looks like this:

```json
{
  "barcode": "SET-001",
  "name": "Basic set",
  "state": "DECONTAMINATION",
  "version": 0,
  "rounds": [{ "number": 1, "startedAt": "2026-01-01T08:00:00Z", "washerLoadId": null }]
}
```

### Change the state

```json
{ "state": "DECONTAMINATION", "version": 3, "reason": "Damaged packaging" }
```

`version` is the version the client last saw. `reason` is needed for some
transitions, at most 500 characters.

### History

```json
[
  {
    "occurredAt": "2026-01-01T09:30:00Z",
    "user": "demo-technician",
    "machine": null,
    "action": "SET_STATE_CHANGED",
    "before": { "state": "STORAGE", "round": 1 },
    "after": { "state": "DECONTAMINATION", "round": 2 },
    "reason": "Damaged packaging"
  }
]
```

`before` is null for `SET_REGISTERED`. Either `user` or `machine` is set, never
both.

## Machines

| Request | Role | Answer |
|---|---|---|
| `POST /api/machines/washers` | SUPERVISOR | 201 with the id and the API key |
| `GET /api/machines` | any | 200 with the id and type of all machines |

```json
{ "id": "WD-SIM-01" }
```

The id is the `machineId` the washer writes in its records: 1 to 31 letters,
digits or hyphens. The answer is the only time the key can be read:

```json
{ "id": "WD-SIM-01", "apiKey": "..." }
```

## Washer loads

| Request | Body | Answer |
|---|---|---|
| `POST /api/washer-loads` | `{"machineId": "WD-SIM-01"}` | 201 with an open load |
| `GET /api/washer-loads` | | 200 with all loads, newest first, without sets |
| `GET /api/washer-loads/{id}` | | 200 with the load |
| `POST /api/washer-loads/{id}/sets` | `{"barcode": "SET-001"}` | 200 with the load. Only sets in DECONTAMINATION. |
| `DELETE /api/washer-loads/{id}/sets/{barcode}` | | 200 with the load |
| `POST /api/washer-loads/{id}/start` | `{"version": 2}` | 200 with the load. Moves the sets to WASHING. |
| `POST /api/washer-loads/{id}/abort` | `{"reason": "..."}` | 200 with the load. Moves the sets back to DECONTAMINATION. |

Any role can use them. Sets can be scanned in and out only while the load is
OPEN. A load looks like this:

```json
{
  "id": 7,
  "machineId": "WD-SIM-01",
  "status": "OPEN",
  "startedAt": null,
  "version": 2,
  "sets": [{ "barcode": "SET-001", "name": "Basic set", "state": "DECONTAMINATION" }]
}
```

`status` is OPEN, STARTED, PASSED, FAILED or ABORTED. `state` is where the set is
now, which can be further than this load.

## Cycle records

`POST /api/machine/cycle-records` is called by a washer, with its key in the
header `X-API-Key`. It uses no session and no CSRF token. The body is the record
as described in `docs/cycle-record.md` of the washer-disinfector-controller
project.

| Status | Meaning |
|---|---|
| 201 | The record is stored. |
| 200 | The same record was already stored. Nothing changed. |
| 409, 422 | See [Errors](#errors). The record is not stored. |

```json
{ "cycleId": "WD-SIM-01-1767225600-1", "washerLoadId": 7 }
```

`washerLoadId` is null when no started load matches. PASS moves the sets of the
load to INSPECTION, FAIL sends them back to DECONTAMINATION.

`GET /api/cycle-records/unmatched` needs a normal login and lists the records
without a load, newest first:

```json
[
  {
    "cycleId": "WD-SIM-01-1767225600-2",
    "machineId": "WD-SIM-01",
    "cycleStartedAt": "2026-01-01T00:00:00Z",
    "result": "FAIL",
    "faultCode": "DOOR_OPENED",
    "receivedAt": "2026-01-01T00:03:21Z"
  }
]
```
