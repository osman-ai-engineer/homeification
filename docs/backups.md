# Backups

The database is backed up every day, and a restore was proved. This page says how both work, and how to restore.

## What is backed up, and when

The `backup` service in `compose.yaml` runs `ops/backup.sh daily` beside the database:

- One backup as soon as it starts, if there is none yet. Then one every day, at the first minute after 2:00 UTC (9:00 pm in the company's time zone, in winter).
- A backup is one file in the folder `backups`, beside `compose.yaml`: `homeification-<date>-<time>.dump`. The folder is never committed (`.gitignore`).
- It is the whole database in `pg_dump`'s own format: every table, row, rule and trigger, also the photos and documents, which are kept in the database.
- A backup is written under another name first, and read back. Only a file that can be read back gets its real name.
- The newest 14 are kept. Older ones are removed.

| Setting (in `.env`) | Meaning | Without it |
|---|---|---|
| `HOMEIFICATION_BACKUP_HOUR` | The hour of the day, in UTC, from which the daily backup is made | `2` |
| `HOMEIFICATION_BACKUPS_KEPT` | How many backups are kept | `14` |

See what it did, and make one now:

```
docker compose logs backup
docker compose exec backup sh /ops/backup.sh once
```

In Git Bash on Windows, put `MSYS_NO_PATHCONV=1` before a command that has a path like `/ops/...` in it, or use PowerShell.

A backup file holds everything customers typed. Keep the folder as private as the database.

## Restore a backup

A restore never writes over a database that exists. It makes a new database beside the running one, and you point the backend at it.

1. Pick the file: `ls backups`
2. Restore it into a new database, here called `homeification_restored`:

   ```
   docker compose exec backup sh /ops/restore.sh /backups/homeification-2026-12-29-223651.dump homeification_restored
   ```

   The script refuses the name of the running database, and a name that exists.
3. Point the backend at it, and start it again. In `compose.yaml`, under `app`, change `HOMEIFICATION_DB_URL` to end in `/homeification_restored`, then:

   ```
   docker compose up -d app
   ```

4. Open http://localhost:8080 and look. The old database is still there, untouched, until you drop it.

The backend runs its migrations when it starts, so a backup from an older version is brought up to date by itself.

## Prove that a restore works

```
docker compose exec backup sh /ops/prove-restore.sh
```

It makes a backup, restores it into a scratch database (`homeification_restore_proof`) beside the running one, counts the rows of every table in both, tries one rule in the copy (a line of the history must still refuse to be changed), and drops the scratch database. It changes nothing in the running database.

With a file name after it, it proves that older backup instead. The running database has changed since then, so the counts are shown side by side and only a restore that fails is an error.

The same scripts are run by the backend's tests (`BackupTest`) against the tests' own PostgreSQL: a finished journey is backed up and restored with every row and rule, a restore over a database that exists is refused, and only the newest backups are kept.

## The proof

Run on this computer on December 29, 2026, at 22:36 UTC, against the running Docker database, which held Maya's journey up to "Signed and paid", and the history of all the test runs.

- Backup: `backups/homeification-2026-12-29-223651.dump`, 1,129,355 bytes.
- Restored into the scratch database `homeification_restore_proof`. The running database was not touched.
- 83 tables, 35,600 rows and 38 triggers came back. Every table had the same number of rows in both.
- The restored history still refused a change.

The tables with rows, as the script printed them (the other 30 tables were empty in both):

| Table | Running | Restored |
|---|---|---|
| `accounts` | 13 | 13 |
| `agreement_terms` | 1 | 1 |
| `agreements` | 1 | 1 |
| `budgets` | 11 | 11 |
| `calls` | 2 | 2 |
| `chats` | 1 | 1 |
| `company_day` | 1 | 1 |
| `crew_members` | 40 | 40 |
| `crews` | 4 | 4 |
| `customers` | 1 | 1 |
| `demo_accounts` | 12 | 12 |
| `departments` | 11 | 11 |
| `emails` | 4 | 4 |
| `employment` | 100 | 100 |
| `employment_rules` | 1 | 1 |
| `flyway_schema_history` | 23 | 23 |
| `generic_roles` | 7 | 7 |
| `goals` | 1 | 1 |
| `help_articles` | 29 | 29 |
| `history` | 27,572 | 27,572 |
| `home_check_guide` | 6 | 6 |
| `homes` | 1 | 1 |
| `hours_worked` | 30 | 30 |
| `installations` | 1 | 1 |
| `insurance` | 2 | 2 |
| `licenses` | 2 | 2 |
| `notes` | 3 | 3 |
| `open_days` | 45 | 45 |
| `outlet_guide` | 9 | 9 |
| `package_guide` | 2 | 2 |
| `pay_runs` | 1 | 1 |
| `payments` | 1 | 1 |
| `payslips` | 3 | 3 |
| `people` | 100 | 100 |
| `photos` | 3 | 3 |
| `policies` | 2 | 2 |
| `price_guide` | 6 | 6 |
| `quote_lines` | 6 | 6 |
| `quotes` | 1 | 1 |
| `requests` | 1 | 1 |
| `requirements` | 1 | 1 |
| `responsibilities` | 10 | 10 |
| `role_access` | 790 | 790 |
| `role_assignments` | 103 | 103 |
| `role_skills` | 6 | 6 |
| `roles` | 115 | 115 |
| `rooms` | 14 | 14 |
| `service_area` | 800 | 800 |
| `sessions` | 5,522 | 5,522 |
| `statuses` | 8 | 8 |
| `teams` | 26 | 26 |
| `training` | 141 | 141 |
| `wants` | 4 | 4 |

The script's last lines:

```
Tables: 83. Rows restored: 35600. Triggers restored: 38.
The restored history still refuses a change: yes
PROVED: the backup restored, and every table has the same number of rows as the running database.
```

## On a cloud

A managed database (such as Amazon RDS) makes its own daily backups and restores to a point in time. There the `backup` service is not needed. `ops/backup.sh` still works against any PostgreSQL it can reach, through `PGHOST`, `PGPORT`, `PGUSER`, `PGPASSWORD` and `PGDATABASE`.
