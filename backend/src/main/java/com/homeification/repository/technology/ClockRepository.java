package com.homeification.repository.technology;

import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Technology's one row that says how far the company's time is ahead of this computer's. */
@Repository
public class ClockRepository {

    private final JdbcClient jdbc;

    public ClockRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long aheadSeconds() {
        return jdbc.sql("select ahead_seconds from company_day where id = 1").query(Long.class).single();
    }

    /**
     * Holds the clock until this piece of work is saved, so two people who move the company in the
     * same moment go one after the other, and the second sees where the first one got to.
     */
    public void hold() {
        jdbc.sql("select id from company_day where id = 1 for update").query(Long.class).single();
    }

    public void aheadSeconds(long seconds) {
        jdbc.sql("update company_day set ahead_seconds = :seconds where id = 1").param("seconds", seconds).update();
    }

    /** The demo state the company last started in, or nothing on a database that has never started. */
    public Optional<String> startedAs() {
        return jdbc.sql("select started_as from company_day where id = 1 and started_as is not null")
                .query(String.class).optional();
    }

    public void startedAs(String state) {
        jdbc.sql("update company_day set started_as = :state where id = 1").param("state", state).update();
    }
}
