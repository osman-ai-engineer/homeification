# Running as a cloud would

Homeification runs on this computer the way a cloud would run it: one package that is told everything through settings, a database outside it, an encrypted connection in front of it, a health check, logs, backups and an alert. This page lists what the package needs and every setting it reads. It is the input for planning AWS.

No secret value is on this page. Values belong in `.env` on this computer, and in the cloud's own secret store there.

## The pieces

| Piece | Here (`compose.yaml`) | On a cloud |
|---|---|---|
| The package: website and backend in one image (`Dockerfile`) | The `app` service, port 8080 | One container. It keeps nothing on its own disk |
| The database | The `db` service, PostgreSQL 17, with a named volume | A managed PostgreSQL 17 |
| The encrypted connection | None: `http://localhost:8080` | A load balancer that ends HTTPS and passes plain HTTP to the package |
| Backups | The `backup` service, a file a day in `backups/` (`backups.md`) | The managed database's own backups |
| The alert | The `watch` service, a line in `alerts/alerts.log` and an incident (`watching.md`) | The cloud's alarm on the load balancer's health check |
| Logs | `docker compose logs app`, one JSON object a line | The cloud's log service reads the container's output |

## The package

- Built in three steps by `Dockerfile`: the website (Node 24), the backend (Java 17, Maven), then the package itself on a Java runtime image. The compilers and their caches stay in the first two steps and are not in the package.
- It holds the backend's `.jar`, the built website, and the `database` folder (the migrations and the made-up starting data). No `.env`, no password of ours, no source code. The passwords of the twelve accounts of the sign-in page of Maya and the staff in `database/seed/demo-accounts.json` are in it on purpose: those accounts are open to everyone. The admin's password is not there. It comes from a setting, and so does whether the admin has a button (`HOMEIFICATION_DEMO_ADMIN_BUTTON`).
- It runs as the user `homeification` (number 10001), not as root.
- It listens on one port, `8080` unless `PORT` says otherwise, and speaks plain HTTP.
- It runs the database's migrations itself when it starts.
- It answers `GET /actuator/health` with `{"status":"UP"}`. A start takes about 20 seconds.
- On a stop signal it finishes the requests it is answering, for up to 20 seconds.

Run **one** copy of it. Two things are kept in its memory and not shared: the counts of the limits for each address, and the schedules (the follow-ups every 15 minutes, the demo starting over at night). Two copies would count separately and run each schedule twice. The follow-ups are safe to run twice. The limits would be twice as wide.

## Every setting the package reads

All are environment variables. "Passed" says whether `compose.yaml` hands the variable from `.env` to the package. The others are set in `compose.yaml` itself.

| Setting | What it is | Without it | Passed from `.env` | On a cloud |
|---|---|---|---|---|
| `HOMEIFICATION_DB_URL` | Where the database is, as a JDBC address | The database on this computer, port 5432 | no | The managed database's address |
| `HOMEIFICATION_DB_USER` | The database user | `homeification` | no | Its user |
| `HOMEIFICATION_DB_PASSWORD` | **Secret.** The database's password | A default for this computer only | yes | From the secret store. Never the default |
| `HOMEIFICATION_ADMIN_PASSWORD` | **Secret.** The admin's password. It is saved scrambled when the package starts | Empty: the admin signs in with the button only. With the button `off` too, nobody can sign in as the admin | yes | From the secret store |
| `HOMEIFICATION_DEMO_ADMIN_BUTTON` | `on`: the sign-in page shows the admin as a button, like the other demo accounts. `off`: the admin signs in with the password only. On a public site this button gives anyone the admin's powers without a password, so set it to `off` there. Any other word stops the package from starting | `on` | yes | `off` |
| `HOMEIFICATION_COOKIE_SECURE` | `true`: the session cookie is sent over HTTPS only | `false` | yes | `true` |
| `HOMEIFICATION_FORWARD_HEADERS` | `native`: believe the load balancer's `X-Forwarded-For` and `X-Forwarded-Proto` headers. `none`: ignore them | `none` | yes | `native` |
| `HOMEIFICATION_RATE_LIMITS` | Makes every limit for one address wider or narrower. `1` is as built, `10` is ten times as many, `0` switches the limits off | `1` | yes | `1`, or more for a class behind one address |
| `HOMEIFICATION_NIGHTLY_RESET_CRON` | When the demo starts over, in the company's time zone (America/New_York). Six fields: second, minute, hour, day, month, weekday. `-` switches it off | `0 0 3 * * *`, 3:00 every night | yes | As here |
| `HOMEIFICATION_LOG_FORMAT` | `ecs`, `logstash` or `gelf`: one JSON object for each log line. Empty: plain lines. `compose.yaml` passes it on as `LOGGING_STRUCTURED_FORMAT_CONSOLE` | `ecs` in Docker, plain outside it | yes | `ecs` |
| `HOMEIFICATION_FOLLOW_UPS_CRON` | When the follow-ups run by themselves. `-` switches them off | Every 15 minutes | no | As here |
| `HOMEIFICATION_MAX_BODY_BYTES` | The most a request may send that is not a photo or a document | `1048576` (1 MB) | no | As here |
| `PORT` | The port the package listens on | `8080` | no | What the cloud expects |
| `HOMEIFICATION_DATABASE_DIR` | Where the migrations and the starting data are | Set in the image: `/app/database` | no | Leave it |
| `HOMEIFICATION_STATIC_DIR` | Where the built website is | Set in the image: `/app/static` | no | Leave it |

Not settings, but fixed in `application.properties`: a session lasts 8 hours; a photo or a document is 5 MB at most.

### Behind a load balancer

Set two things together: `HOMEIFICATION_FORWARD_HEADERS=native` and `HOMEIFICATION_COOKIE_SECURE=true`. Then:

- The limits count each visitor's own address, not the balancer's.
- The cookies are marked `Secure`, and every answer carries `Strict-Transport-Security` (one year, with subdomains), so a browser never falls back to plain HTTP.
- Only a balancer on a private network address is believed (10.x, 172.16–31.x, 192.168.x, and this computer). A cloud's load balancer is one.

Leave both off when visitors reach the package directly, as on this computer. With `native` and no balancer in front, anyone could write the headers themselves and never reach a limit. With the secure cookie over plain HTTP, nobody could sign in.

The balancer should: end HTTPS, send plain HTTP to port 8080, send HTTP visitors on to HTTPS, ask `/actuator/health` for its health check, and allow uploads of 40 MB (six files of 5 MB and the form around them).

## The settings of the two helpers

Neither is needed on a cloud that has a managed database and its own alarm.

| Setting | Read by | What it is | Without it |
|---|---|---|---|
| `PGHOST`, `PGPORT`, `PGUSER`, `PGDATABASE` | `backup`, `watch` | Where the database is | Set in `compose.yaml` |
| `PGPASSWORD` | `backup`, `watch` | **Secret.** The database's password. `compose.yaml` takes it from `HOMEIFICATION_DB_PASSWORD` | |
| `HOMEIFICATION_BACKUP_HOUR` | `backup` | The hour, in UTC, from which the daily backup is made | `2` |
| `HOMEIFICATION_BACKUPS_KEPT` | `backup` | How many backups are kept | `14` |
| `HOMEIFICATION_BACKUP_DIR` | `backup` | The folder inside the container | `/backups` |
| `HOMEIFICATION_WATCH_URL` | `watch` | The health check's address | `http://app:8080/actuator/health` |
| `HOMEIFICATION_WATCH_SECONDS` | `watch` | How often it asks | `30` |
| `HOMEIFICATION_WATCH_START_SECONDS` | `watch` | How long a start may take before it is an alert | `300` |
| `HOMEIFICATION_ALERTS_LOG` | `watch` | The alerts file inside the container | `/alerts/alerts.log` |

## The settings of the tests

| Setting | Read by | What it is | Without it |
|---|---|---|---|
| `HOMEIFICATION_URL` | The browser tests | Where Homeification runs | `http://localhost:8080` |
| `HOMEIFICATION_ADMIN_PASSWORD` | The browser tests | **Secret.** The admin's password, to start the demo over where the admin has no button | They sign in with the button |
| `HOMEIFICATION_RECORD_RESULTS` | The browser tests | `off`: a whole run does not write its result on "Test results" | A whole run writes it |
| `HOMEIFICATION_SPEED_TABLE` | `every-page.spec.ts` | A file to write the table of page times to, such as `docs/speed-table.md` | Nothing is written |
| `HOMEIFICATION_LENGTH_TABLE` | `every-page.spec.ts` | A file to write the table of page lengths to, such as `docs/page-lengths-table.md` | Nothing is written |

## What is safe already

| | How |
|---|---|
| Passwords | Saved scrambled (bcrypt). A session and a private link are saved only as fingerprints |
| Secrets | None in the code or the image. `.env` is never committed |
| Every answer | `Content-Security-Policy` (only our own files; nobody may frame the pages), `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy: no-referrer`, `Permissions-Policy` (no camera, microphone, place or payment) |
| Forged requests | The session cookie is `HttpOnly` and `SameSite=Strict`, and every change needs the token header |
| Limits for one address | Wrong sign-ins (20 in 10 minutes), the buttons of the sign-in page (300 in 10 minutes), the chatbot, the contact form and the private links. One account is also paused for 15 minutes after five wrong passwords |
| Size | A request body is 1 MB at most; a photo or a document 5 MB |
| Errors | A visitor never sees an error's inside, only one sentence and the request's number |
| The actuator | Only the health check is open |
| Files | The website's own files are sent compressed. The ones with a fingerprint in their name are kept by the browser for a year; pages and answers of the API are never kept |

## What a cloud still has to bring

- The certificate and the domain, on the load balancer.
- A managed PostgreSQL 17, reachable only from the package, with its own backups.
- A secret store for the two passwords.
- An alarm on the health check, and somewhere the logs are kept.
- A decision about the nightly start-over: on a cloud that sleeps at night it must run when the package wakes, or be done by hand from the demo controls.
- Nothing for email or payments: emails are rows in the database, and payments are pretend.
