package com.homeification.repository.operations;

import com.homeification.model.operations.OpenDay;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Operations' open days. */
@Repository
public class OpenDayRepository {

    private static final String DAY = """
            select d.day, d.installations, d.visits,
                   (select count(*) from visits v where v.day = d.day and v.part = 'Morning') as morning,
                   (select count(*) from visits v where v.day = d.day and v.part = 'Afternoon') as afternoon,
                   (select count(*) from installations i where i.day = d.day and i.freed_at is null) as taken
            from open_days d
            """;

    private final JdbcClient jdbc;

    public OpenDayRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static OpenDay day(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new OpenDay(rs.getObject("day", LocalDate.class), rs.getInt("installations"), rs.getInt("visits"),
                rs.getInt("morning"), rs.getInt("afternoon"), rs.getInt("taken"));
    }

    /** Opens a day with the usual room, unless it is open already. */
    public void open(LocalDate day, int installations, int visits) {
        jdbc.sql("""
                insert into open_days (day, installations, visits) values (:day, :installations, :visits)
                on conflict (day) do nothing
                """)
                .param("day", day).param("installations", installations).param("visits", visits).update();
    }

    /** The open days after one day, the nearest first. */
    public List<OpenDay> after(LocalDate day, int limit) {
        return jdbc.sql(DAY + "where d.day > :day order by d.day limit :limit")
                .param("day", day).param("limit", limit).query(OpenDayRepository::day).list();
    }

    /**
     * Holds a day until this piece of work is saved. Everyone who books or plans on that day waits
     * here, so two of them can never see the same free place.
     */
    public Optional<OpenDay> hold(LocalDate day) {
        if (jdbc.sql("select day from open_days where day = :day for update").param("day", day)
                .query((rs, n) -> rs.getObject("day", LocalDate.class)).optional().isEmpty()) {
            return Optional.empty();
        }
        return jdbc.sql(DAY + "where d.day = :day").param("day", day).query(OpenDayRepository::day).optional();
    }

    public void change(LocalDate day, int installations, int visits) {
        jdbc.sql("update open_days set installations = :installations, visits = :visits where day = :day")
                .param("installations", installations).param("visits", visits).param("day", day).update();
    }

    /** The most places taken in one half of a day, whatever their numbers. */
    public int highestSlot(LocalDate day) {
        return jdbc.sql("select coalesce(max(slot), 0) from visits where day = :day").param("day", day)
                .query(Integer.class).single();
    }
}
