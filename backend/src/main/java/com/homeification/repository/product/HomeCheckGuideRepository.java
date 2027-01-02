package com.homeification.repository.product;

import com.homeification.model.product.HomeCheckGuide.Step;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Product and Services' home-check guide. */
@Repository
public class HomeCheckGuideRepository {

    private final JdbcClient jdbc;

    public HomeCheckGuideRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<Step> all() {
        return jdbc.sql("select id, position, what_to_do, what_to_photograph from home_check_guide order by position, id")
                .query((rs, n) -> new Step(rs.getInt("id"), rs.getInt("position"), rs.getString("what_to_do"),
                        rs.getString("what_to_photograph")))
                .list();
    }

    /** Holds the guide until this piece of work is saved, so two people can't reorder it at the same moment. */
    public void hold() {
        jdbc.sql("lock table home_check_guide in share row exclusive mode").update();
    }

    /** Adds a step at the end of the guide. */
    public void add(String whatToDo, String whatToPhotograph) {
        jdbc.sql("""
                insert into home_check_guide (position, what_to_do, what_to_photograph)
                values ((select coalesce(max(position), 0) + 1 from home_check_guide), :do, :photograph)
                """)
                .param("do", whatToDo).param("photograph", whatToPhotograph).update();
    }

    public void change(int id, String whatToDo, String whatToPhotograph) {
        jdbc.sql("update home_check_guide set what_to_do = :do, what_to_photograph = :photograph where id = :id")
                .param("do", whatToDo).param("photograph", whatToPhotograph).param("id", id).update();
    }

    public void place(int id, int position) {
        jdbc.sql("update home_check_guide set position = :position where id = :id")
                .param("position", position).param("id", id).update();
    }

    public void remove(int id) {
        jdbc.sql("delete from home_check_guide where id = :id").param("id", id).update();
    }

    public void empty() {
        jdbc.sql("truncate table home_check_guide restart identity").update();
    }
}
