#!/bin/sh
# Watches the website, and raises an alert when it is down.
#
# Every HOMEIFICATION_WATCH_SECONDS (30 unless set) it asks the health check. When the answer is not
# UP twice in a row, it writes an ALERT line in the alerts log, and enters an incident that Security
# sees on its "Incidents" page. When the website answers again, it writes a RECOVERED line.
# Nothing leaves this computer: no email, no outside service.
#
# The incident is written straight into the database, because the backend is the thing that is down.
set -u

URL="${HOMEIFICATION_WATCH_URL:-http://app:8080/actuator/health}"
EVERY="${HOMEIFICATION_WATCH_SECONDS:-30}"
LOG="${HOMEIFICATION_ALERTS_LOG:-/alerts/alerts.log}"
# How long a start may take before "not up yet" is an alert.
START_SECONDS="${HOMEIFICATION_WATCH_START_SECONDS:-300}"

mkdir -p "$(dirname "$LOG")"

say() {
    line="$(date -u +%Y-%m-%dT%H:%M:%SZ) $*"
    echo "$line"
    echo "$line" >> "$LOG"
}

up() {
    wget -q -T 5 -O - "$URL" 2> /dev/null | grep -q '"status":"UP"'
}

incident() {
    psql -q -v ON_ERROR_STOP=1 -c "
        insert into incidents (what_happened, happened_at, entered_by_name, entered_at)
        values ('The website was down: its health check did not answer. The watcher noticed it. The time is this computer''s own, not the company''s clock.',
                now(), 'The watcher', now())" > /dev/null 2>&1 \
        || echo "$(date -u +%Y-%m-%dT%H:%M:%SZ) The incident could not be entered: the database did not answer either"
}

state=starting
fails=0
since="$(date +%s)"
echo "$(date -u +%Y-%m-%dT%H:%M:%SZ) Watching $URL every $EVERY seconds; alerts go to $LOG"

while true; do
    if up; then
        if [ "$state" = down ]; then
            say "RECOVERED The website answers again, after $(( $(date +%s) - since )) seconds"
        fi
        state=up
        fails=0
    else
        fails=$((fails + 1))
        now="$(date +%s)"
        if [ "$state" = up ] && [ "$fails" -ge 2 ]; then
            state=down
            since="$now"
            say "ALERT The website is down: $URL did not answer UP"
            incident
        elif [ "$state" = starting ] && [ $((now - since)) -ge "$START_SECONDS" ]; then
            state=down
            say "ALERT The website did not start: $URL has not answered UP for $START_SECONDS seconds"
            incident
        fi
    fi
    sleep "$EVERY"
done
