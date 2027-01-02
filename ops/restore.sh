#!/bin/sh
# Restores a backup into a NEW database, beside the one that is running.
#
#   restore.sh <backup file> <new database name>
#
# It never writes over a database that exists: the running one stays as it is until you point the
# backend at the new one (HOMEIFICATION_DB_URL). docs/backups.md has the steps.
set -eu

file="${1:-}"
target="${2:-}"
if [ -z "$file" ] || [ -z "$target" ]; then
    echo "Usage: restore.sh <backup file> <new database name>" >&2
    exit 2
fi
if [ ! -f "$file" ]; then
    echo "There is no backup file $file." >&2
    exit 2
fi
case "$target" in
    *[!a-z0-9_]*)
        echo "A database name has only small letters, numbers and _." >&2
        exit 2
        ;;
esac
if [ "$target" = "${PGDATABASE:-}" ]; then
    echo "Refused: $target is the running database. Restore into a new one." >&2
    exit 1
fi
if [ "$(psql -d postgres -Atc "select count(*) from pg_database where datname = '$target'")" != "0" ]; then
    echo "Refused: a database called $target exists already. Pick another name, or drop it first." >&2
    exit 1
fi

createdb "$target"
pg_restore --no-owner --no-privileges --exit-on-error --dbname="$target" "$file"
# A restore brings no statistics, and without them PostgreSQL guesses how to read a table.
psql -q -v ON_ERROR_STOP=1 -d "$target" -c "analyze"
echo "Restored $file into the database $target."
