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
| 404 | `NOT_RECALLED` | This load was not recalled, so there is no report. |
| 404 | `SET_NOT_IN_LOAD` | The set is not in this load. |
| 404 | `RECORD_NOT_FOUND` | No cycle record has this cycleId. |
| 409 | `BARCODE_TAKEN` | The barcode is already registered. |
| 409 | `TRANSITION_NOT_ALLOWED` | The transition is not in the table in [design.md](design.md#allowed-transitions). |
| 409 | `LOAD_REQUIRED` | The transition follows from a washer or sterilizer load and cannot be requested directly. |
| 409 | `OTHER_ENDPOINT_REQUIRED` | Inspecting and issuing a set have their own endpoints. |
| 409 | `INSPECTION_REQUIRED` | The set has not passed inspection in this round. |
| 409 | `ALREADY_INSPECTED` | The set already passed inspection. |
| 409 | `SET_NOT_STERILE` | The set has not passed sterilization in this round. |
| 409 | `LOAD_RECALLED` | The sterilizer load of this set was recalled. |
| 409 | `CYCLE_NOT_PASSED` | Indicator results and recalls need a load with a passed cycle. |
| 409 | `INDICATOR_CHANGE_NOT_ALLOWED` | Allowed are PENDING to PASS or FAIL, and PASS to FAIL. |
| 409 | `ALREADY_RECALLED` | A load is recalled only once. |
| 409 | `MACHINE_ID_TAKEN` | The machine id is already registered. |
| 409 | `SET_NOT_READY` | The set is not in the state that this load needs. |
| 409 | `SET_ALREADY_IN_LOAD` | The set is already in a load. |
| 409 | `LOAD_NOT_OPEN` | The load was already started. |
| 409 | `LOAD_NOT_STARTED` | The load is still open or already finished. |
| 409 | `LOAD_EMPTY` | A load needs at least one set to start. |
| 409 | `MACHINE_BUSY` | The machine already has a started load. |
| 409 | `CYCLE_ID_CONFLICT` | The cycleId was already received with different content. |
| 409 | `RECORD_MATCHED` | The cycle record belongs to a load, so it needs no review. |
| 409 | `ALREADY_REVIEWED` | A cycle record is reviewed only once. |
| 409 | `STALE_VERSION` | Someone else changed this. Reload it and try again. |
| 413 | `CONTENT_TOO_LARGE` | The request is larger than 64 KB. Only in the public demo. |
| 422 | `SCHEMA_VERSION_UNKNOWN` | Only `schemaVersion` 1 is supported. |
| 422 | `PROGRAM_NOT_ALLOWED` | The program does not count as evidence. |
| 422 | `START_TIME_MISSING` | The record has no start time. |
| 422 | `RECORD_INCONSISTENT` | The record contradicts itself. |
| 429 | `TOO_MANY_LOGINS` | Too many login attempts from one address. Only in the public demo. |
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
| `POST /api/sets/{barcode}/inspection` | any | 200 with the changed set |
| `POST /api/sets/{barcode}/issue` | any | 200 with the case and the indicator result |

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
  "rounds": [
    {
      "number": 1,
      "startedAt": "2026-01-01T08:00:00Z",
      "washerLoadId": null,
      "inspectionResult": null,
      "sterilizerLoadId": null,
      "caseReference": null,
      "usedAt": null
    }
  ]
}
```

### Change the state

```json
{ "state": "DECONTAMINATION", "version": 3, "reason": "Damaged packaging" }
```

`version` is the version the client last saw. `reason` is needed for some
transitions, at most 500 characters.

This endpoint is for returning a set to DECONTAMINATION from STORAGE, IN_USE or
QUARANTINE. All other changes follow from a load, an inspection or issuing.

### Record an inspection

```json
{ "result": "FAIL", "version": 2, "reason": "Stain on the forceps" }
```

The set must be in INSPECTION. PASS allows it into a sterilizer load. FAIL needs a
reason and sends it to DECONTAMINATION. A PASS can be corrected to FAIL while the
set is not in a sterilizer load.

### Issue a set to a case

```json
{ "caseReference": "CASE-0001", "version": 4 }
```

The set must be in STORAGE. The reference is always `CASE-` and four digits and
must be fictional. The set moves to IN_USE:

```json
{
  "barcode": "SET-001",
  "caseReference": "CASE-0001",
  "indicatorResult": "PENDING",
  "warning": "The biological indicator result is still pending. This load can still be recalled."
}
```

`warning` is null when the indicator has passed.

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
| `POST /api/machines/sterilizers` | SUPERVISOR | 201 with the id and type. A sterilizer has no API key. |
| `GET /api/machines` | any | 200 with the id and type of all machines |

```json
{ "id": "WD-SIM-01" }
```

An id has 1 to 31 letters, digits or hyphens. For a washer it is the `machineId` in
its records, and the answer is the only time its key can be read:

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

## Sterilizer loads

| Request | Body | Answer |
|---|---|---|
| `POST /api/sterilizer-loads` | `{"machineId": "ST-01"}` | 201 with an open load |
| `GET /api/sterilizer-loads` | | 200 with all loads, newest first, without sets |
| `GET /api/sterilizer-loads/{id}` | | 200 with the load |
| `POST /api/sterilizer-loads/{id}/sets` | `{"barcode": "SET-001"}` | 200 with the load. Only sets in INSPECTION with a PASS. |
| `DELETE /api/sterilizer-loads/{id}/sets/{barcode}` | | 200 with the load |
| `POST /api/sterilizer-loads/{id}/start` | `{"version": 2}` | 200 with the load. Moves the sets to STERILIZATION. |
| `POST /api/sterilizer-loads/{id}/cycle-result` | `{"result": "PASS"}` | 200 with the load. PASS moves the sets to STORAGE, FAIL to DECONTAMINATION. |

Any role can use them. A load looks like a washer load with two more fields.
`indicatorResult` is null until the cycle passes and then PENDING. `recalledAt` is
null unless the load was recalled. `status` is OPEN, STARTED, PASSED or FAILED. There is no abort: a cycle that did not finish is
recorded as FAIL.

## Indicator results and recalls

| Request | Role | Body | Answer |
|---|---|---|---|
| `POST /api/sterilizer-loads/{id}/indicator-result` | SUPERVISOR | `{"result": "FAIL"}` | 200 with the load, without its sets. FAIL also recalls the load. |
| `POST /api/sterilizer-loads/{id}/recall` | SUPERVISOR | `{"reason": "..."}` | 200 with the report |
| `GET /api/sterilizer-loads/{id}/recall` | any | | 200 with the report |

Both need a load with a passed cycle. A failed indicator after a recall is recorded
without a second recall, and a passed one does not cancel a recall.

The report:

```json
{
  "loadId": 3,
  "machineId": "ST-01",
  "startedAt": "2026-01-01T10:00:00Z",
  "indicatorResult": "FAIL",
  "recalledAt": "2026-01-02T08:00:00Z",
  "reason": "Biological indicator failed",
  "counts": { "inUse": 1, "usedAndReturned": 0, "quarantined": 1, "returnedUnused": 0 },
  "sets": [
    {
      "barcode": "SET-001",
      "name": "Basic set",
      "category": "IN_USE",
      "affectedRound": 1,
      "atRecall": { "state": "IN_USE", "round": 1 },
      "now": { "state": "IN_USE", "round": 1 },
      "caseReference": "CASE-0001",
      "usedAt": "2026-01-01T14:00:00Z"
    }
  ],
  "loadsToReview": []
}
```

- `sets` is ordered by urgency: IN_USE, USED_AND_RETURNED, QUARANTINED,
  RETURNED_UNUSED. The meaning of each is in
  [design.md](design.md#dr-003-a-recall-starts-from-the-round-not-from-the-set).
- `affectedRound` is the round that used the recalled load. `caseReference` and
  `usedAt` belong to that round.
- `atRecall` never changes. `now`, `category` and `counts` are current.
- `loadsToReview` lists other loads of the same sterilizer without a passed
  indicator, up to the nearest passed ones before and after. They are not recalled;
  a supervisor decides. The fields are those of the load list.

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
    "receivedAt": "2026-01-01T00:03:21Z",
    "review": null
  }
]
```

`POST /api/cycle-records/{cycleId}/review` marks an unmatched record as reviewed. It
needs the role SUPERVISOR and a reason of at most 500 characters:

```json
{ "reason": "Test run after maintenance" }
```

The answer is 200 with the record. It stays in the list, and no set moves. `review`
is then no longer null:

```json
{
  "reviewedAt": "2026-01-01T09:00:00Z",
  "reviewedBy": "demo-supervisor",
  "reason": "Test run after maintenance"
}
```
