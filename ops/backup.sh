#!/bin/sh
# Backs up Homeification's database.
#
#   backup.sh once     one backup now
#   backup.sh daily    one backup now if today has none, then one every day at the backup hour
#
# A backup is one file, homeification-<date>-<time>.dump, in pg_dump's own format. It is written
# under another name first and checked, so a file with the right name is always a whole backup.
# The newest HOMEIFICATION_BACKUPS_KEPT files are kept (14 unless set), and older ones are removed.
#
# The database is found through PGHOST, PGPORT, PGUSER, PGPASSWORD and PGDATABASE.
set -eu

DIR="${HOMEIFICATION_BACKUP_DIR:-/backups}"
KEPT="${HOMEIFICATION_BACKUPS_KEPT:-14}"
HOUR="${HOMEIFICATION_BACKUP_HOUR:-2}"

say() {
    echo "$(date -u +%Y-%m-%dT%H:%M:%SZ) $*"
}

once() {
    mkdir -p "$DIR"
    file="$DIR/homeification-$(date -u +%Y-%m-%d-%H%M%S).dump"
    if ! pg_dump --format=custom --no-owner --no-privileges --file="$file.part"; then
        rm -f "$file.part"
        say "BACKUP FAILED: pg_dump could not read the database"
        return 1
    fi
    # A backup that can't be read back is not a backup.
    if ! pg_restore --list "$file.part" > /dev/null; then
        rm -f "$file.part"
        say "BACKUP FAILED: the file could not be read back"
        return 1
    fi
    mv "$file.part" "$file"
    say "Backed up to $file ($(wc -c < "$file") bytes)"
    # Keep the newest ones. The names sort by date.
    ls -1 "$DIR"/homeification-*.dump | sort -r | tail -n +"$((KEPT + 1))" | while read -r old; do
        rm -f "$old"
        say "Removed the old backup $old"
    done
}

daily() {
    say "Backing up every day at $HOUR:00 UTC, keeping the newest $KEPT, in $DIR"
    while true; do
        today="$(date -u +%Y-%m-%d)"
        hour="$(date -u +%H)"
        # ${hour#0} takes a leading zero off, so 08 is read as 8.
        if ! ls "$DIR"/homeification-"$today"-*.dump > /dev/null 2>&1 && [ "${hour#0}" -ge "$HOUR" ]; then
            once || say "The next try is in ten minutes"
            if ! ls "$DIR"/homeification-"$today"-*.dump > /dev/null 2>&1; then
                sleep 600
                continue
            fi
        fi
        sleep 60
    done
}

case "${1:-}" in
    once) once ;;
    daily)
        # The first backup doesn't wait for the hour: a new computer has one within a minute.
        if ! ls "$DIR"/homeification-*.dump > /dev/null 2>&1; then
            once || true
        fi
        daily
        ;;
    *)
        echo "Usage: backup.sh once | daily" >&2
        exit 2
        ;;
esac
