# Sterile Processing Tracker

A web app that follows surgical instrument sets through cleaning and sterilization, and
finds every affected set when a sterilizer load fails.

**Live demo: https://steril.89.167.113.165.sslip.io**

| Account | Password |
|---|---|
| `demo-supervisor` | `steril-demo` |
| `demo-technician` | `steril-demo` |

![Overview page with one load waiting for its indicator result and the number of sets in each state](docs/images/overview.png)

> This is an educational project, not certified medical software. All data is invented.
> Never enter patient data. The demo is reset every night.

## The problem

A hospital uses the same instrument sets again and again. After each use, a set is washed,
inspected, sterilized and stored. A sterilizer load is checked with a biological indicator,
and its result can arrive after the sets have left the sterilizer. Some may already be in
use.

If that result is bad, two questions matter: which sets were in the load, and where are
they now? This app records every step of every set, so it can answer both at once.

## Try it in 2 minutes

1. Open the [live demo](https://steril.89.167.113.165.sslip.io) and log in as
   `demo-supervisor`.
2. The overview says that one load is waiting for an indicator result. Click **Show loads**,
   then **Load 1**. It contains four sets: two in storage, one in use, one already used and
   returned.
3. Under **Biological indicator**, choose **Failed**, click **Save result** and confirm.
4. The recall report opens. The set that is in use now comes first, with its case
   reference. The two stored sets were moved to quarantine.
5. Click **DEMO-03** to see the full history of that set.

Everyone shares the demo. If someone has already recalled Load 1 today, open **Recalls** to
see the report.

![Recall report: one set is in use now in CASE-0001, one was used and returned, two were moved to quarantine](docs/images/recall-report.png)

<details>
<summary>Screenshot: history of one set</summary>

![History of set DEMO-03, from its registration to the recall, with the time and the user or machine of each step](docs/images/set-history.png)

</details>

## How it is built

```mermaid
flowchart LR
    user["Browser<br/>keyboard or USB scanner"] -->|HTTPS| web["nginx<br/>React app"]
    web -->|"/api"| backend["Spring Boot<br/>rules, recall, audit log"]
    washer["Washer<br/>JSON cycle record"] -->|API key| web
    backend --> db[("PostgreSQL")]
```

- **Backend:** Java 21, Spring Boot, Spring Security, JPA, Flyway, PostgreSQL 18
- **Frontend:** React, TypeScript, Vite, Tailwind CSS, TanStack Query
- **Tests:** JUnit with Testcontainers and a real PostgreSQL, Vitest, Playwright
- **Delivery:** Docker, GitHub Actions, images on GitHub Container Registry

## Design decisions

- **A recall starts from the reprocessing round, not from the set.** A set that was used and
  washed again has already started a new round. Looking only at its latest load would miss
  exactly the sets that were used.
  ([DR-003](docs/design.md#dr-003-a-recall-starts-from-the-round-not-from-the-set))
- **A washer record counts only for the right load.** It must match the machine and a short
  time window. An old record can never prove that a newer load was washed.
  ([DR-004](docs/design.md#dr-004-a-cycle-record-matches-only-inside-a-time-window))
- **The database protects the audit log.** A trigger refuses to change or delete events, and
  each event is saved in the same transaction as the change it describes.
  ([DR-012](docs/design.md#dr-012-the-database-refuses-changes-to-the-audit-log))
- **Users get a conflict, a recall waits.** When two people change the same set, the second
  one has to reload. A recall must not fail like that, so it locks the sets first.
  ([DR-011](docs/design.md#dr-011-optimistic-locking-for-users-short-locks-for-recalls-and-records))
- **A pending indicator warns but does not block.** The set can be used, and the history
  keeps what was known at that moment.
  ([DR-023](docs/design.md#dr-023-a-pending-indicator-warns-but-does-not-block))

All decisions, with the options that were rejected, are in [docs/design.md](docs/design.md).
The endpoints are in [docs/api.md](docs/api.md).

## Works with the washer simulator

[washer-disinfector-controller](https://github.com/chaiwat123431/washer-disinfector-controller)
is a second project of mine: a washer controller in C++ that runs in a PC simulator. It
prints a JSON record for each cycle, and this app reads that format.

I tested them together by hand: a passed cycle moves the sets to inspection, a cycle with a
fault sends them back, and a record of the short `Demo` program is refused. There is no
direct connection. The simulator only prints the record, and it has to be sent to the API
with a tool like `curl`. In the live demo, a small part of the backend plays the washer
instead.

## Run it locally

You need Git, Java 21, Node.js 22 and Docker.

```sh
git clone https://github.com/chaiwat123431/sterile-processing-tracker.git
cd sterile-processing-tracker
docker compose up -d
cd backend
DEMO_PASSWORD=my-local-password ./mvnw spring-boot:run -Dspring-boot.run.profiles=demo
```

In a second terminal, from the root of the repository:

```sh
cd frontend
npm ci
npm run dev
```

Open http://localhost:5173 and log in as `demo-supervisor` or `demo-technician` with the
password you chose. Without the `demo` profile there are no users and no data.

## Run the tests

Each block starts from the root of the repository. The backend tests start their own
database in Docker.

```sh
cd backend
./mvnw verify
```

```sh
cd frontend
npm ci
npm run lint
npm test
```

The end-to-end test plays the full story in a browser. It uses the two servers from above
if they are running, and starts them if not. The password must be the same:

```sh
docker compose up -d
cd frontend
npx playwright install chromium
DEMO_PASSWORD=my-local-password npm run e2e
```

## Known limits

- Sterilizer results are typed in by a user. Only washers send their own records.
- Single instruments inside a set and storage expiry dates are not tracked.
- The report shows where a set was used, but not what was done about it afterwards.
- There is no screen to manage users or to register machines.
- Some pages send one request for each set, which would be slow with many sets.
- It was never used or tested in a hospital.

The full list is in [docs/design.md](docs/design.md#known-limits). How the demo runs on its
server is described in [deploy/README.md](deploy/README.md).

## License

[MIT](LICENSE)
