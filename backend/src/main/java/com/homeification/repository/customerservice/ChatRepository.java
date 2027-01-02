package com.homeification.repository.customerservice;

import com.homeification.model.customerservice.ChatWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Counts who opened the chatbot. Someone who leaves no details is only counted. */
@Repository
public class ChatRepository {

    private final JdbcClient jdbc;

    public ChatRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long open(OffsetDateTime openedAt) {
        return jdbc.sql("insert into chats (opened_at) values (:at) returning id")
                .param("at", openedAt).query(Long.class).single();
    }

    public void leftDetails(long chatId) {
        jdbc.sql("update chats set left_details = true where id = :id").param("id", chatId).update();
    }

    /** The counts of one week, from its Monday up to the next one. */
    public ChatWeek week(LocalDate monday, OffsetDateTime from, OffsetDateTime to) {
        return jdbc.sql("""
                select (select count(*) from chats where opened_at >= :from and opened_at < :to) as opened,
                       (select count(*) from chats where opened_at >= :from and opened_at < :to and left_details) as left_details,
                       (select count(*) from outside_area where asked_at >= :from and asked_at < :to) as outside
                """)
                .param("from", from).param("to", to)
                .query((rs, n) -> new ChatWeek(monday, rs.getLong("opened"), rs.getLong("left_details"),
                        rs.getLong("opened") - rs.getLong("left_details"), rs.getLong("outside")))
                .single();
    }
}
