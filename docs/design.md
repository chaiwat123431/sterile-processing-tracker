# Design

This document explains how the tracker works and why. It is an educational
project, not certified medical software. Values marked *assumption* are our own
choice, not taken from a standard.

Contents: [set states](#set-states), [transitions](#allowed-transitions),
[data model](#data-model), [decision records](#decision-records),
[gaps in the specification](#gaps-in-the-specification),
[known limits](#known-limits).

## Set states

```mermaid
stateDiagram-v2
    [*] --> DECONTAMINATION: set registered
    DECONTAMINATION --> WASHING: washer load started
    WASHING --> INSPECTION: washer record PASS
    WASHING --> DECONTAMINATION: washer record FAIL or load aborted
    INSPECTION --> STERILIZATION: inspected and sterilizer load started
    INSPECTION --> DECONTAMINATION: inspection failed
    STERILIZATION --> STORAGE: sterilizer cycle PASS
    STERILIZATION --> DECONTAMINATION: sterilizer cycle FAIL
    STORAGE --> IN_USE: issued to a case
    STORAGE --> DECONTAMINATION: returned unused
    STORAGE --> QUARANTINE: load recalled
    IN_USE --> DECONTAMINATION: returned after use
    QUARANTINE --> DECONTAMINATION: released by supervisor
```

Every arrow into DECONTAMINATION starts a new reprocessing round (DR-002).

## Allowed transitions

Anything not in this table is refused. A supervisor can do everything a
technician can. "System" means the change follows from another event in the same
transaction, not from a user moving the set.

| # | From | To | Condition | Role |
|---|---|---|---|---|
| 1 | (new) | DECONTAMINATION | Set is registered with a unique barcode. Opens round 1. | SUPERVISOR |
| 2 | DECONTAMINATION | WASHING | The washer load holding the set is started. No other started load on that machine. | TECHNICIAN |
| 3 | WASHING | INSPECTION | A matching cycle record has result PASS. | System (washer API key) |
| 4 | WASHING | DECONTAMINATION | A matching cycle record has result FAIL. | System (washer API key) |
| 5 | WASHING | DECONTAMINATION | The started washer load is aborted, with a reason. | TECHNICIAN |
| 6 | INSPECTION | STERILIZATION | Inspection PASS is recorded for this round, and the sterilizer load holding the set is started. No other started load on that machine. | TECHNICIAN |
| 7 | INSPECTION | DECONTAMINATION | Inspection FAIL is recorded, with a reason. After a PASS this is only possible while the set is not in a sterilizer load. | TECHNICIAN |
| 8 | STERILIZATION | STORAGE | The load's cycle result is PASS. The indicator may still be PENDING. | TECHNICIAN |
| 9 | STERILIZATION | DECONTAMINATION | The load's cycle result is FAIL. | TECHNICIAN |
| 10 | STORAGE | IN_USE | A fictional case reference like CASE-0001 is given. The load used in this round has not been recalled. | TECHNICIAN |
| 11 | STORAGE | DECONTAMINATION | The set is returned unused, with a reason. | TECHNICIAN |
| 12 | STORAGE | QUARANTINE | The load used in the set's current round is recalled, after a failed indicator or by hand (DR-014). | System (SUPERVISOR starts the recall) |
| 13 | IN_USE | DECONTAMINATION | The set comes back after use. | TECHNICIAN |
| 14 | QUARANTINE | DECONTAMINATION | The set is released, with a reason. | SUPERVISOR |

## Data model

```mermaid
erDiagram
    INSTRUMENT_SET ||--|{ REPROCESSING_ROUND : "goes through"
    WASHER_LOAD |o--o{ REPROCESSING_ROUND : "washes"
    STERILIZER_LOAD |o--o{ REPROCESSING_ROUND : "sterilizes"
    MACHINE ||--o{ WASHER_LOAD : "runs"
    MACHINE ||--o{ STERILIZER_LOAD : "runs"
    MACHINE ||--o{ CYCLE_RECORD : "sends"
    WASHER_LOAD |o--o| CYCLE_RECORD : "is proven by"
    REPROCESSING_ROUND ||--o| RECALLED_SET : "was recalled as"
    APP_USER |o--o{ AUDIT_EVENT : "causes"
    MACHINE |o--o{ AUDIT_EVENT : "causes"
    APP_USER |o--o{ CYCLE_RECORD : "reviews"

    INSTRUMENT_SET {
        bigint id PK
        string barcode UK
        string name
        string state
        bigint version "optimistic lock"
    }
    REPROCESSING_ROUND {
        bigint id PK
        bigint set_id FK
        int round_number "unique per set"
        bigint washer_load_id FK "nullable"
        bigint sterilizer_load_id FK "nullable"
        string inspection_result "nullable"
        string case_reference "nullable, fictional"
        timestamp started_at
        timestamp used_at "nullable"
        bigint version "optimistic lock"
    }
    MACHINE {
        string id PK "machineId in the record"
        string type "WASHER or STERILIZER"
        string api_key_hash "washers only"
    }
    WASHER_LOAD {
        bigint id PK
        string machine_id FK
        string status "OPEN, STARTED, PASSED, FAILED, ABORTED"
        timestamp started_at "nullable"
        bigint version "optimistic lock"
    }
    CYCLE_RECORD {
        string cycle_id PK
        string machine_id FK
        bigint washer_load_id FK "null when unmatched"
        timestamp cycle_started_at
        string result
        jsonb content "parsed record, not raw text"
        timestamp received_at
        timestamp reviewed_at "nullable, only when unmatched"
        bigint reviewed_by_id FK "nullable"
        string review_reason "nullable"
    }
    STERILIZER_LOAD {
        bigint id PK
        string machine_id FK
        string status "OPEN, STARTED, PASSED, FAILED"
        string indicator_result "PENDING, PASS, FAIL, null before a cycle PASS"
        timestamp started_at "nullable"
        timestamp recalled_at "nullable"
        string recall_reason "nullable"
        bigint version "optimistic lock"
    }
    RECALLED_SET {
        bigint id PK
        bigint round_id FK "unique, the round that used the load"
        string state_at_recall
        int round_at_recall "can be a later round"
    }
    APP_USER {
        bigint id PK
        string username UK
        string password_hash
        string role "TECHNICIAN or SUPERVISOR"
        boolean demo "login only in the demo profile"
    }
    AUDIT_EVENT {
        bigint id PK
        bigint user_id FK "null for a machine"
        string machine_id FK "null for a user"
        string action
        string entity_type
        string entity_id
        jsonb before_state "null on create"
        jsonb after_state
        string reason "nullable"
        timestamp occurred_at
    }
```

## Decision records

### DR-001: Store the current state and also an audit log

The set row holds its current state. Every change also writes an audit event in
the same transaction, so either both are saved or neither is.

**Rejected:** event sourcing, where the state is rebuilt from events. It gives
the same history but needs projections and replay, which this project does not
need.

### DR-002: Every entry into DECONTAMINATION starts a new round

A failed wash, a failed inspection and a used set all begin a new round. A round
therefore has at most one washer load, one sterilizer load and one use, and
these can be plain columns on the round.

**Rejected:** a new round only after use. A round could then contain several
loads, and a recall would have to work out which of them counted.

### DR-003: A recall starts from the round, not from the set

The recall selects the rounds that used the recalled load. For each round:

| Situation | Action | Category in the report |
|---|---|---|
| The set is still in use from this round | Report with the case reference | IN_USE |
| It was used in this round and has come back | Report with the case reference | USED_AND_RETURNED |
| It is in STORAGE in this same round | Move to QUARANTINE | QUARANTINED |
| It left storage without being used | Report | RETURNED_UNUSED |

The order is the urgency: a set in use now comes first. A set that was used and has
since been sterilized in another load stays where it is, but its earlier use is
still reported.

**Rejected:** looking up the last sterilizer load of each set. It misses sets
that have already started another round, and those are the ones that were used.

### DR-004: A cycle record matches only inside a time window

A record matches the machine's started load when all of these are true:

- the cycle started at or after the load was started, compared in whole seconds
- the cycle started at most 15 minutes after that (*assumption*)
- the cycle started at most 5 seconds after the server received the record
  (*assumption*, room for small clock differences)

The lower limit stops an old record from matching a new load. The upper limit
stops the reverse: if a record is lost, a later cycle must not prove that the
old load was washed. This needs the washer and server clocks to be synchronized.
If they are not, the record stays unmatched and no set moves forward. The end time
is not used: the washer simulator can run faster than real time, so its end time
is often in the future.

**Rejected:** matching the next record that arrives from the machine. Records
can be delayed or resent, so arrival order proves nothing.

### DR-005: Unmatched records are kept but never matched later

They are stored and shown to users. The match is tried once, on arrival. If the
sets were really washed, the load is aborted and they are washed again.

**Rejected:** letting a user link a record to a load by hand. It is convenient,
but it replaces machine evidence with an opinion.

### DR-006: Refused records are not stored

A record gets 422 when its program is not on the allow-list, it has no start
time, its `schemaVersion` is not 1, or it contradicts itself. These records
contradict themselves:

- PASS with a fault code, or FAIL without one
- PASS with an A0 below 3000, the washer's target for this program, or without A0
- a `cycleId` that does not start with the record's own machine and start time

The refusal is written to the application log only. The allow-list contains
`Standard` (*assumption*); everything else, including `Demo`, is refused.

**Rejected:** a block-list with only `Demo`. A new test program would then count
as evidence until someone remembered to block it.

### DR-007: `cycleId` is the primary key, content is compared as JSON

A resend with equal content returns 200 and changes nothing. Different content
returns 409. The content is compared as parsed JSON, so spacing and field order
do not matter. The primary key also protects against two equal requests at the
same moment.

**Rejected:** comparing the raw text. A harmless formatting change would look
like a conflict.

### DR-008: An API key belongs to one washer

A supervisor registers the washer and sees its key once. Only a SHA-256 hash is
stored. A record whose `machineId` is not the key's machine gets 403.

**Rejected:** one shared key. Any washer could then send evidence for another.
Also rejected: BCrypt for keys. It is slow on purpose, to protect passwords that
people can guess. A random 256-bit key cannot be guessed, and a plain hash can be
looked up directly.

### DR-009: Sets change state when a load starts, not when they are scanned

Scanning puts a set in an OPEN load and it can be taken out again. Starting the
load moves all its sets together. Because the load is a column on the round, a
set cannot be in two loads at once. A partial unique index allows only one
started load per machine.

**Rejected:** changing state on each scan. A scanning mistake would need a
backwards transition that does not exist in the real process.

### DR-010: An indicator result can change only from PASS to FAIL

It can be recorded only after a cycle PASS. A wrong PASS can be corrected to
FAIL, which starts the recall in the same transaction. A FAIL is final. The
database refuses a FAIL on a load that is not recalled.

**Rejected:** making every result final. A mistyped PASS would then leave
unsterile sets in storage. Also rejected: allowing FAIL to PASS, because it
would quietly cancel a recall.

### DR-011: Optimistic locking for users, short locks for recalls and records

Sets, rounds and loads have a version. If two users change the same row, the
second one gets 409 and reloads. To change a set or start a load, the client also
sends the version it last saw, so a change based on an old screen is refused.
Scanning raises the version of the load, so a scan and a start cannot both succeed
at the same moment.

A cycle record is different. A washer cannot reload and decide, so the record
locks the started load for its short transaction. If a user is aborting the load,
the record waits and is then stored as unmatched.

A recall is different too. It must not fail because someone is using one of the
sets, so it takes two locks in its transaction:

1. **The load.** A second recall or indicator result waits and then sees the first.
2. **All sets that used the load,** in the order of their id. Only then are their
   rounds read.

This decides what happens when a set is issued during a recall:

| Who gets the set first | Result |
|---|---|
| The issue | The recall waits for it, then finds the set IN_USE and reports it with its case. |
| The recall | The issue waits, then fails with 409 because the version has changed. The set is in QUARANTINE. |

Transactions that change several sets always do it in the order of the id, so two
of them cannot wait for each other's sets.

An earlier version of this decision let the recall run again after a conflict.
The locks give the same result without a retry that could itself fail.

**Rejected:** locking rows while a user is working on them. Conflicts are rare
here, and a forgotten lock would block other users.

### DR-012: The database refuses changes to the audit log

A trigger rejects UPDATE, DELETE and TRUNCATE on the audit table. The code that
writes an event refuses to run outside a transaction, so an event is always saved
or rolled back together with its change.

Each event has exactly one actor, a user or a machine. A CHECK constraint makes
sure of it.

**Rejected:** relying only on the application having no update method. A bug or a
manual query could still change history.

### DR-013: One application, packages by feature

All transition rules live in one class, so the table above can be compared with
the code and tested directly. The set has no setter for its state: its only
method for changing it checks the rules first.

**Rejected:** separate services for washing, sterilization and recall. A recall
must change sets and write audit events in one transaction, which is simple in
one database and hard across several.

### DR-014: A supervisor can recall a load by hand

Some problems are not found by the indicator, for example a cycle result that
was typed in wrong. A supervisor can recall any load with a cycle PASS and must
give a reason. The same recall logic runs as for a failed indicator (DR-003), so
both give the same report.

A load is recalled once, and a recall is final. If the indicator fails after a
recall by hand, the result is recorded without a second recall. If it passes, the
recall stays, because the supervisor's reason still exists.

**Rejected:** editing the cycle result to FAIL. It would hide that the sets had
been released. Also rejected: recording a false indicator FAIL to force a
recall, because the history would then contain a test result that never existed.

### DR-015: Login with a server session

Spring Security keeps the login in a server session. The browser only holds an
HttpOnly session cookie. Browsers send cookies automatically, so CSRF protection
is on for every change, including login and logout. Passwords are stored as
BCrypt hashes. Every endpoint needs a login unless it is explicitly opened;
only login and health are.

**Rejected:** JWT. A token stays valid after logout until it expires, unless the
server keeps a list of revoked tokens, which is a session again. It also has to
be stored somewhere in the browser where scripts often can read it.

### DR-016: One origin in production

One web server delivers the built frontend and passes `/api` on to the backend, so the
browser talks to one origin and no CORS rules are needed. During development Vite does the
same.

**Rejected:** hosting the frontend separately. It needs CORS and cookies that
work across sites, which is more to configure and easier to get wrong. Also rejected:
the backend delivers the frontend itself, which was the first plan. A separate web server
can limit login attempts and request sizes before they reach the backend.

### DR-017: Demo users work only in the demo profile

The `demo` profile creates one user per role, with a password taken from an
environment variable. The rows stay in the database afterwards, so they are
marked as demo and their login is refused when the profile is not active.

**Rejected:** only creating them in the demo profile. Starting the same database
without the profile would leave working demo accounts behind.

### DR-018: Login is built before the set workflow

Every change made by a person then has a real user in the audit log from the
first event on.

**Rejected:** building the workflow first with a placeholder user. The oldest
part of the history would not say who did what.

### DR-019: Machines and browsers have separate security rules

Paths under `/api/machine/` accept only an API key and never create a session.
All other paths accept only the browser login. CSRF protection is off for
machines, because a browser never sends an API key by itself.

**Rejected:** a technical user account for each washer. It would need a password
and a session, and the audit log could not tell machines from people.

### DR-020: Washer and sterilizer loads are separate tables

They look alike until they are started, but they end differently: one by a
machine record, the other by a user and later by an indicator. The rules for sets
are shared, because both kinds of load go through the same service for sets.

**Rejected:** one load table with a type. Several columns and status values would
be valid for only one of the types, and constraints would become harder to read.

### DR-021: The database also checks the order of a round

A round can only have a sterilizer load after an inspection PASS, and a case
reference only after a sterilizer load. The application checks this first and
gives a clear error. The constraints are the second barrier against a bug.

**Rejected:** checking only in the application. This order is the reason a set
can be trusted, so one mistake in the code should not be enough to break it.

### DR-022: A case reference is CASE- and four digits

The format (*assumption*) is checked in the application and in the database, so a
patient name cannot be stored by accident.

**Rejected:** free text with a note not to enter patient data. People make
mistakes, and the audit log cannot be corrected afterwards.

### DR-023: A pending indicator warns but does not block

Issuing such a set is allowed. The answer contains a warning, and the audit event
stores the indicator result at that moment, so it is visible later what was known
when the set was issued.

**Rejected:** blocking the set until the indicator result arrives. It is safer,
but the recall exists because sets are used before the result is known.

### DR-024: The report stores the past and looks up the present

At the recall, the state and round of each set are written to `recalled_set`, and
a trigger refuses every later change. Where the set is now is read when the report
is opened. The category follows the present: when a set in use comes back, it
moves from IN_USE to USED_AND_RETURNED.

**Rejected:** saving the whole report as one document. It would be out of date as
soon as a set moves. Also rejected: working out the past from the audit log, which
would make the report depend on the exact wording of old events.

### DR-025: The report lists other loads to review, but does not recall them

A failed indicator may mean that the sterilizer was already failing earlier. The
report lists the loads of the same sterilizer that have no passed indicator
themselves and none between them and the recalled load. This covers the time from
the last passed indicator before the recalled load to the next one after it. Loads
that are still running are listed. Loads with a failed cycle are not, because their
sets were all sent back. The list is always current, so it gets shorter when
indicators pass. A supervisor decides about each load.

The range is taken from the CDC Guideline for Disinfection and Sterilization in
Healthcare Facilities, 2008, recommendation 16.e. After a single positive indicator
with a method other than steam, it treats items as nonsterile "dating from the
sterilization cycle having the last negative biologic indicator to the next cycle
showing satisfactory biologic indicator results" ([CDC recommendations][cdc-rec]).
"Negative" there is a passed indicator here.

For steam the guideline is less strict: a single positive test does not require a
recall of objects other than implants, unless the sterilizer or the procedure is
defective (16.f). It describes the wider range as "a more conservative approach"
([CDC sterilizing practices][cdc-practice]). The tracker does not know the method
of a sterilizer, so it always shows the wider range. Recalling the failed load
itself after one failed indicator is also stricter than 16.f. That is a rule of
this project.

**Rejected:** recalling all these loads automatically. It could empty the storage
because of one bad test, and the guideline leaves room for judgement.

[cdc-rec]: https://www.cdc.gov/infection-control/hcp/disinfection-sterilization/summary-recommendations.html
[cdc-practice]: https://www.cdc.gov/infection-control/hcp/disinfection-sterilization/sterilizing-practices.html

### DR-026: The screens always show what the server says

After every change, successful or not, the frontend loads all data on the screen
again. One click can move many sets, and after a version conflict the user must
see the current data before trying again. A change is never repeated or held back
while offline, because it was based on a screen that may be old by then. When the
answer is lost, the message says that the change may or may not have been saved.

The role only decides which actions are shown. The backend checks every request.

**Rejected:** updating the screen before the server answers. It feels faster, but
it could show a set as sterilized or issued when the backend has refused it.

### DR-027: The demo has invented data and plays one washer

With the `demo` profile, an empty demo is filled with invented sets through the
REST API, so the data follows the same rules and has a real history. Nobody has a
washer at home, so the profile also creates PASS records for the machine
`WD-DEMO-01`, five seconds after its load was started (*assumption*). They are checked and
matched like all other records. Only the API key is skipped, because they never
leave the application.

**Rejected:** a button that marks a load as washed. It would be a way around the
cycle record that also exists outside the demo. Also rejected: inserting the demo
data with SQL, which could create states that the rules do not allow.

### DR-028: A recall is open until all its sets are back in decontamination

The overview shows recalls that still need work. The backend does not store when a
recall is finished, so the overview derives it from the report: a recall is open while
at least one of its sets is still in the affected round, which means in use or in
quarantine. The Recalls page always lists every recall, open or not. An open recall
says nothing about the follow-up of a case where a set was used.

**Rejected:** showing every recall on the overview. The list would only grow, and a
new recall would be easy to miss. Also rejected: a button to close a recall. It needs
a new endpoint and a rule about who may close it.

### DR-029: A review closes an unmatched record but proves nothing

Unmatched records are never matched later (DR-005), so without a review they would
need attention forever. A supervisor marks a record as reviewed and gives a reason. Who,
when and why are stored on the record, and the audit event is written in the same
transaction. The record is not deleted, and no load or set changes: the sets still have
to be washed again.

A record is reviewed once and the review is final. The record is locked while it is
reviewed, so of two supervisors at the same moment the second gets 409 and sees the
first review. The database refuses an incomplete review and a review of a matched record.

**Rejected:** deleting the record. It is evidence that a cycle took place. Also rejected:
hiding it after some days, because nobody would have to look at it.

### DR-030: The public demo is open to everyone and starts again every night

The demo runs in three containers behind the HTTPS proxy of another project on the same
server, see [deploy/README.md](../deploy/README.md). Only the web container can be reached
by that proxy. All containers have memory and CPU limits (*assumption*), so that the demo
cannot slow down the other project much.

- The demo password is public, and the login page of this build shows it. So an account is
  never locked after failed logins, because anyone could lock out everyone. Instead the web
  server allows 10 login attempts per minute for each address (*assumption*), because every
  attempt costs a BCrypt calculation.
- Requests are limited to 64 KB (*assumption*). The largest normal request is far smaller.
- The web server tells the backend that every request came over HTTPS, which makes the
  cookies Secure. This is true because only the HTTPS proxy can reach it.
- Everyone can change the data, so a script drops the database every night. The backend
  then creates the tables and the demo data in the normal way (DR-027).

**Rejected:** deleting the rows. The audit log refuses it (DR-012), and a way around that
rule should not exist in the code. Also rejected: a read-only demo, because the recall can
only be understood by trying it.

## Gaps in the specification

Rules that were missing, unclear or in conflict in `CLAUDE.md`. We chose the
option that is safest for a set: when in doubt, it is reprocessed.

| # | Gap | Choice |
|---|---|---|
| 1 | Unclear: does a set sent back by a washer FAIL start a new round or continue the old one? | New round, for every entry into DECONTAMINATION (DR-002). |
| 2 | Missing: what a sterilizer cycle FAIL does. | All sets go to DECONTAMINATION. No recall is needed, because no set has left the load. |
| 3 | Missing: what a failed inspection does, and proof that inspection happened. | FAIL goes to DECONTAMINATION. A sterilizer load only accepts sets with a recorded PASS. |
| 4 | Conflict: one started load per machine, but a lost record would block the machine forever. | A load can be aborted. Its sets go to DECONTAMINATION, never forward. |
| 5 | Missing: only "older record, newer load" is excluded, not a later record matching an old load. | Time window (DR-004). |
| 6 | Conflict: unmatched records are stored, but some records are refused. | Refused means invalid as evidence and not stored. Unmatched means valid but without a load, and stored (DR-005, DR-006). |
| 7 | Missing: may a set be used while its indicator is PENDING? The recall rules imply yes. | Allowed, with a visible warning. The audit event stores the indicator status at that moment. |
| 8 | Missing: can a result be corrected? | Only an indicator, and only from PASS to FAIL (DR-010). A wrong sterilizer cycle PASS is handled with a manual recall (DR-014). |
| 9 | Missing: a stored set that is not used, for example with damaged packaging. | It goes to DECONTAMINATION with a reason. Without this, someone would have to invent a use. |
| 10 | Missing: who records sterilizer cycle results and who registers sets. | Technicians record cycle results. Supervisors register sets. |
| 11 | Missing: which machine an API key may speak for. | Only its own (DR-008). |

## Known limits

- The tracker does not know which loads contain implants or which method a
  sterilizer uses. Guidelines treat these differently (DR-025).
- The report does not record what was done about a set that was used.
- Storage expiry dates and single instruments inside a set are not tracked.
- Sterilizer results are typed in by a user, not sent by the machine.
- There is no screen or endpoint to manage users. Outside the demo profile they
  are added in the database.
- Failed logins are limited only by the web server of the public demo (DR-030), not by the
  backend itself.
- In the public demo, visitors see what others typed until the next reset.
- An API key cannot be replaced or withdrawn yet. This needs a change in the
  database.
- Issuing cannot be undone. A set issued by mistake goes back through
  DECONTAMINATION and its round keeps the case reference.
- An unused open load cannot be deleted, only emptied and used again.
- Machines can only be registered through the API, there is no screen for it yet.
- The Overview, Inspection and Issue pages send one request for each set in
  INSPECTION or STORAGE, and the Overview one for each recalled load, because the lists
  do not contain these details. With many sets this is slow. An endpoint with a summary
  would solve it.
- Sessions are kept in memory, so a restart logs everyone out.
