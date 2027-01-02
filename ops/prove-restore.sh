#!/bin/sh
# Proves that a backup can be restored.
#
#   prove-restore.sh            makes a backup now, and proves that one
#   prove-restore.sh <file>     proves an older backup (the running database has changed since, so
#                               its counts are shown beside, and only a failed restore is an error)
#
# The backup is restored into a scratch database beside the running one, never over it. Then every
# table is counted in both, and one rule of the database is tried in the scratch copy: a line of the
# history must still refuse to be changed. The scratch database is dropped at the end.
set -eu

HERE="$(dirname "$0")"
DIR="${HOMEIFICATION_BACKUP_DIR:-/backups}"
SCRATCH="homeification_restore_proof"

fresh=yes
file="${1:-}"
if [ -n "$file" ]; then
    fresh=no
else
    sh "$HERE/backup.sh" once
    file="$(ls -1 "$DIR"/homeification-*.dump | sort -r | head -n 1)"
fi

dropdb --if-exists "$SCRATCH"
sh "$HERE/restore.sh" "$file" "$SCRATCH"

counts() {
    # Every table of ours, with how many rows it has.
    psql -d "$1" -At -F ' ' -c "
        select table_name, (xpath('/row/n/text()', query_to_xml('select count(*) as n from public.' || quote_ident(table_name), false, true, '')))[1]::text
        from information_schema.tables
        where table_schema = 'public' and table_type = 'BASE TABLE'
        order by table_name"
}

running="$(counts "$PGDATABASE")"
restored="$(counts "$SCRATCH")"

echo
echo "Backup: $file"
printf '%-28s %10s %10s\n' "table" "running" "restored"
different=0
tables=0
rows=0
for table in $(echo "$running" | cut -d ' ' -f 1); do
    a="$(echo "$running" | grep "^$table " | cut -d ' ' -f 2)"
    b="$(echo "$restored" | grep "^$table " | cut -d ' ' -f 2 || true)"
    mark=""
    if [ "$a" != "${b:-missing}" ]; then
        mark="  <-- different"
        different=$((different + 1))
    fi
    printf '%-28s %10s %10s%s\n' "$table" "$a" "${b:-missing}" "$mark"
    tables=$((tables + 1))
    rows=$((rows + ${b:-0}))
done

# The rules came back too: the history still refuses a change.
if psql -d "$SCRATCH" -c "update history set what = what where id = (select min(id) from history)" > /dev/null 2>&1; then
    rule="NO: the restored history let a line be changed"
    different=$((different + 1))
else
    rule="yes"
fi
triggers="$(psql -d "$SCRATCH" -Atc "select count(*) from pg_trigger where not tgisinternal")"

dropdb "$SCRATCH"

echo
echo "Tables: $tables. Rows restored: $rows. Triggers restored: $triggers."
echo "The restored history still refuses a change: $rule"
if [ "$fresh" = no ]; then
    echo "This was an older backup, so the counts may differ from the running database. It restored without an error."
    exit 0
fi
if [ "$different" -ne 0 ]; then
    echo "NOT PROVED: $different difference(s). If someone used the website during the proof, run it again."
    exit 1
fi
echo "PROVED: the backup restored, and every table has the same number of rows as the running database."
