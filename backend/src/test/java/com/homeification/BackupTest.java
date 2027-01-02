package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import com.homeification.service.technology.MayasJourney;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.utility.MountableFile;

/**
 * Part 9: "the database is backed up daily, and a restore is proved once". These run the real scripts
 * from the `ops` folder inside the tests' PostgreSQL, the same way the `backup` service runs them.
 */
class BackupTest extends TestBase {

    private static final String[] AS_THE_BACKUP_SERVICE = {"env", "PGUSER=" + POSTGRES.getUsername(),
        "PGPASSWORD=" + POSTGRES.getPassword(), "PGDATABASE=" + POSTGRES.getDatabaseName(),
        "HOMEIFICATION_BACKUP_DIR=/tmp/backups", "HOMEIFICATION_BACKUPS_KEPT=2"};

    private static ExecResult run(String... command) throws Exception {
        for (String script : new String[] {"backup.sh", "restore.sh", "prove-restore.sh"}) {
            POSTGRES.copyFileToContainer(MountableFile.forHostPath("../ops/" + script), "/ops/" + script);
        }
        String[] whole = new String[AS_THE_BACKUP_SERVICE.length + command.length];
        System.arraycopy(AS_THE_BACKUP_SERVICE, 0, whole, 0, AS_THE_BACKUP_SERVICE.length);
        System.arraycopy(command, 0, whole, AS_THE_BACKUP_SERVICE.length, command.length);
        return POSTGRES.execInContainer(whole);
    }

    @Test
    void aBackupOfAFinishedJourneyRestoresWithEveryRowAndEveryRule() throws Exception {
        demo.startOver(MayasJourney.FINISHED, null);
        long statuses = count("statuses");
        assertThat(statuses).isGreaterThan(5);

        ExecResult proof = run("sh", "/ops/prove-restore.sh");

        assertThat(proof.getStdout()).as(proof.getStdout() + proof.getStderr())
                .contains("PROVED: the backup restored, and every table has the same number of rows")
                .contains("The restored history still refuses a change: yes")
                .doesNotContain("different");
        assertThat(proof.getExitCode()).isZero();
        // The table shows the journey's rows on both sides.
        assertThat(proof.getStdout()).containsPattern("statuses\\s+" + statuses + "\\s+" + statuses);
        // The scratch copy is gone, and the running database was never touched.
        assertThat(jdbc.sql("select count(*) from pg_database where datname = 'homeification_restore_proof'")
                .query(Long.class).single()).isZero();
        assertThat(count("statuses")).isEqualTo(statuses);
    }

    @Test
    void aRestoreNeverWritesOverADatabaseThatExists() throws Exception {
        assertThat(run("sh", "/ops/backup.sh", "once").getExitCode()).isZero();
        String newest = run("sh", "-c", "ls -1 /tmp/backups/homeification-*.dump | sort -r | head -n 1").getStdout().strip();
        assertThat(newest).endsWith(".dump");

        ExecResult overTheRunningOne = run("sh", "/ops/restore.sh", newest, POSTGRES.getDatabaseName());
        assertThat(overTheRunningOne.getExitCode()).isEqualTo(1);
        assertThat(overTheRunningOne.getStderr()).contains("Refused").contains("is the running database");

        ExecResult overAnother = run("sh", "/ops/restore.sh", newest, "postgres");
        assertThat(overAnother.getExitCode()).isEqualTo(1);
        assertThat(overAnother.getStderr()).contains("exists already");

        ExecResult noSuchFile = run("sh", "/ops/restore.sh", "/tmp/backups/none.dump", "somewhere_new");
        assertThat(noSuchFile.getExitCode()).isEqualTo(2);
        assertThat(count("people")).isEqualTo(100);
    }

    @Test
    void onlyTheNewestBackupsAreKept() throws Exception {
        for (int i = 0; i < 4; i++) {
            assertThat(run("sh", "/ops/backup.sh", "once").getExitCode()).isZero();
            // The file's name carries the second it was made.
            Thread.sleep(1100);
        }
        String kept = run("sh", "-c", "ls -1 /tmp/backups/homeification-*.dump | wc -l").getStdout().strip();
        assertThat(kept).isEqualTo("2");
        assertThat(run("sh", "-c", "ls /tmp/backups/*.part 2>/dev/null | wc -l").getStdout().strip()).isEqualTo("0");
    }

    @Test
    void aRestoredDatabaseKnowsItsTablesAtOnce() throws Exception {
        assertThat(run("sh", "/ops/backup.sh", "once").getExitCode()).isZero();
        String newest = run("sh", "-c", "ls -1 /tmp/backups/homeification-*.dump | sort -r | head -n 1").getStdout().strip();
        try {
            ExecResult restored = run("sh", "/ops/restore.sh", newest, "restored_for_a_test");
            assertThat(restored.getExitCode()).as(restored.getStderr()).isZero();
            assertThat(run("psql", "-d", "restored_for_a_test", "-Atc", "select last_analyze is not null from pg_stat_user_tables where relname = 'people'")
                    .getStdout().strip()).isEqualTo("t");
        } finally {
            run("dropdb", "--if-exists", "restored_for_a_test");
        }
    }
}
