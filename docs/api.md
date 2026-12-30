# API

All bodies are JSON unless noted. Every endpoint needs a login, except
`POST /api/auth/login` and `GET /actuator/health`.

## Sessions and CSRF

Login creates a session, held in an HttpOnly cookie. Every response to a request
without a CSRF token sets the cookie `XSRF-TOKEN`. Send its value in the header
`X-XSRF-TOKEN` with every POST, including login and logout. The token changes at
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
| 403 | `CSRF_TOKEN_INVALID` | The CSRF token is missing or wrong. |
| 403 | `FORBIDDEN` | The user's role does not allow this. |
| 404 | `SET_NOT_FOUND` | No set has this barcode. |
| 409 | `BARCODE_TAKEN` | The barcode is already registered. |
| 409 | `TRANSITION_NOT_ALLOWED` | The transition is not in the table in [design.md](design.md#allowed-transitions). |
| 409 | `LOAD_REQUIRED` | The transition depends on a washer or sterilizer load. Loads are not built yet, so it is refused. |
| 409 | `STALE_VERSION` | Someone else changed the set. Reload it and try again. |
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
  "rounds": [{ "number": 1, "startedAt": "2026-01-01T08:00:00Z" }]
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
    "action": "SET_STATE_CHANGED",
    "before": { "state": "STORAGE", "round": 1 },
    "after": { "state": "DECONTAMINATION", "round": 2 },
    "reason": "Damaged packaging"
  }
]
```

`before` is null for `SET_REGISTERED`.
