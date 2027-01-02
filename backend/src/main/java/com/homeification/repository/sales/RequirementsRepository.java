package com.homeification.repository.sales;

import com.homeification.model.sales.Want;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes what Sales and Marketing confirmed on the first call, and what the customer asked for. */
@Repository
public class RequirementsRepository {

    /** The part of the requirements that has its own row. The rest is on the home, the rooms and the request. */
    public record Saved(long homeId, String heardFrom, String ownWords, String whatElse, String plugsOff,
            String neverOff, String counts,
            String firstCheck, String confirmedBy, OffsetDateTime confirmedAt) {
    }

    private final JdbcClient jdbc;

    public RequirementsRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void add(long requestId, String ownWords, String whatElse, String plugsOff, String neverOff, String counts,
            String firstCheck, long confirmedBy, OffsetDateTime confirmedAt) {
        jdbc.sql("""
                insert into requirements (request_id, own_words, what_else, plugs_off, never_off, counts, first_check,
                                          said_yes, confirmed_by, confirmed_at)
                values (:request, :own, :else, :plugs, :never, :counts, :check, true, :by, :at)
                """)
                .param("request", requestId).param("own", ownWords).param("else", whatElse).param("plugs", plugsOff)
                .param("never", neverOff).param("counts", counts).param("check", firstCheck)
                .param("by", confirmedBy).param("at", confirmedAt).update();
    }

    public void wants(long requestId, List<Want> wants) {
        int position = 0;
        for (Want want : wants) {
            jdbc.sql("insert into wants (request_id, position, what, how_to_try) values (:request, :position, :what, :how)")
                    .param("request", requestId).param("position", ++position).param("what", want.what())
                    .param("how", want.howToTry()).update();
        }
    }

    public Optional<Saved> ofRequest(long requestId) {
        return jdbc.sql("""
                select r.home_id, r.heard_from, q.own_words, q.what_else, q.plugs_off, q.never_off, q.counts,
                       q.first_check, q.confirmed_at,
                       p.first_name || ' ' || p.last_name as confirmed_by
                from requirements q
                join requests r on r.id = q.request_id
                join people p on p.id = q.confirmed_by
                where q.request_id = :request
                """)
                .param("request", requestId)
                .query((rs, n) -> new Saved(rs.getLong("home_id"), rs.getString("heard_from"),
                        rs.getString("own_words"), rs.getString("what_else"),
                        rs.getString("plugs_off"), rs.getString("never_off"), rs.getString("counts"),
                        rs.getString("first_check"), rs.getString("confirmed_by"),
                        rs.getObject("confirmed_at", OffsetDateTime.class)))
                .optional();
    }

    public List<Want> wantsOf(long requestId) {
        return jdbc.sql("select what, how_to_try from wants where request_id = :request order by position")
                .param("request", requestId)
                .query((rs, n) -> new Want(rs.getString("what"), rs.getString("how_to_try")))
                .list();
    }
}
