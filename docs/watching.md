# Watching

How we know that Homeification is running, and what we see when it is not.

## The health check

`GET /actuator/health` answers `{"status":"UP"}` when the backend runs and reaches its database, and 503 with `"status":"DOWN"` when it doesn't. It says nothing else: no details, no versions.

It is the only part of the actuator that is open. `/actuator/env`, `/actuator/metrics` and the rest answer 404, also for the admin.

Three things ask it:

| Who asks | How often | What it does with the answer |
|---|---|---|
| Docker (`healthcheck` of `app` in `compose.yaml`) | Every 5 seconds | Shows the container as `healthy` or `unhealthy` in `docker compose ps` |
| The watcher (the `watch` service) | Every 30 seconds | Raises the alert below |
| A cloud's load balancer, later | Its own setting | Stops sending visitors to a package that is down |

## Staying up

- `restart: unless-stopped` on every service: when the backend or the database stops, or the computer restarts, Docker starts it again.
- The backend stops gently: on a stop it finishes the requests it is answering, for up to 20 seconds.
- The backend waits for the database before it starts (`depends_on` with `service_healthy`).

## The alert when the site is down

The `watch` service runs `ops/watch.sh`. When the health check does not answer UP twice in a row, it does two things:

1. It writes a line in `alerts/alerts.log` (the folder is beside `compose.yaml`, and git ignores it):

   ```
   2026-12-29T23:10:04Z ALERT The website is down: http://app:8080/actuator/health did not answer UP
   2026-12-29T23:11:35Z RECOVERED The website answers again, after 91 seconds
   ```

2. It enters an incident, which Security sees on its "Incidents" page: "The website was down: its health check did not answer…", entered by "The watcher". Security closes it with what we did, like any other incident.

A website that never comes up after a start gets the same alert after 5 minutes.

No email is sent and no outside service is used: nothing leaves this computer. On a cloud, the cloud's own alarm takes the watcher's place (see `running-as-a-cloud-would.md`).

Things to know:

- The watcher writes the incident straight into the database, because the backend is the thing that is down. If the database is down too, only the log line is written.
- The incident's time is the computer's own time. The company's clock (January 2027 in the demo) is a different one.
- Starting the demo over, by hand or at night, empties the incidents. The lines in `alerts/alerts.log` stay.

Read the alerts with:

```
cat alerts/alerts.log
docker compose logs watch
```

## Error logs

Every request gets a number of its own. It is in the answer's `X-Request-Id` header, and in every log line the request writes.

When something nobody expected happens, the visitor sees one sentence and the number, never the error itself:

```json
{ "message": "Something went wrong on our side. Please try again in a moment.", "requestId": "3ea8004f-99a7" }
```

The log has the whole error with the same number. In Docker each log line is one JSON object (the `ecs` format), the way a cloud's log service reads them:

```
docker compose logs app | grep 3ea8004f-99a7
docker compose logs app | grep '"level":"ERROR"'
```

Every request that ends with a status of 500 or above also writes one ERROR line with its method and address. The address is written without what follows a `?`, and a private link is never in an address at all (it travels after a `#`, which the browser does not send).

Set `HOMEIFICATION_LOG_FORMAT=` (empty) in `.env` for plain lines instead of JSON. Run from your own computer (`./mvnw spring-boot:run`), the lines are plain, with the number in square brackets.

What the company itself did is not in these logs but in the history: Security's "History" page shows who did what, and what was refused.
