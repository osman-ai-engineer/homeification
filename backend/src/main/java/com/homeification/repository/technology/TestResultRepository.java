package com.homeification.repository.technology;

import com.homeification.model.technology.TestResult;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Technology's results of the test runs. Rows are never changed or deleted. */
@Repository
public class TestResultRepository {

    private final JdbcClient jdbc;

    public TestResultRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long add(String suite, String version, int passed, int failed) {
        return jdbc.sql("""
                insert into test_results (suite, version, passed, failed)
                values (:suite, :version, :passed, :failed)
                returning id
                """)
                .param("suite", suite).param("version", version).param("passed", passed).param("failed", failed)
                .query(Long.class).single();
    }

    /** The newest runs first. */
    public List<TestResult> newest(int limit) {
        return jdbc.sql("""
                select id, suite, version, ran_at, passed, failed
                from test_results
                order by ran_at desc, id desc
                limit :limit
                """)
                .param("limit", limit)
                .query((rs, n) -> new TestResult(rs.getLong("id"), rs.getString("suite"), rs.getString("version"),
                        rs.getObject("ran_at", OffsetDateTime.class), rs.getInt("passed"), rs.getInt("failed")))
                .list();
    }
}
