package com.homeification.repository.product;

import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Product and Services' outlet guide. */
@Repository
public class OutletGuideRepository {

    /** One kind of machine, and what it does. */
    public record Row(int id, String name, String behaviour) {
    }

    private final JdbcClient jdbc;

    public OutletGuideRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<Row> all() {
        return jdbc.sql("select id, name, behaviour from outlet_guide order by position, id")
                .query((rs, n) -> new Row(rs.getInt("id"), rs.getString("name"), rs.getString("behaviour")))
                .list();
    }

    public Optional<Row> byId(int id) {
        return jdbc.sql("select id, name, behaviour from outlet_guide where id = :id").param("id", id)
                .query((rs, n) -> new Row(rs.getInt("id"), rs.getString("name"), rs.getString("behaviour")))
                .optional();
    }

    /** The machine with this name, whatever its capitals, or nothing. */
    public Optional<Row> byName(String name) {
        return jdbc.sql("select id, name, behaviour from outlet_guide where lower(name) = lower(:name)")
                .param("name", name)
                .query((rs, n) -> new Row(rs.getInt("id"), rs.getString("name"), rs.getString("behaviour")))
                .optional();
    }

    /** Adds a machine at the end of the guide. If another has this name already, nothing is added. */
    public boolean add(String name, String behaviour) {
        return jdbc.sql("""
                insert into outlet_guide (name, behaviour, position)
                values (:name, :behaviour, (select coalesce(max(position), 0) + 1 from outlet_guide))
                on conflict do nothing
                """)
                .param("name", name).param("behaviour", behaviour).update() == 1;
    }

    public void change(int id, String name, String behaviour) {
        jdbc.sql("update outlet_guide set name = :name, behaviour = :behaviour where id = :id")
                .param("name", name).param("behaviour", behaviour).param("id", id).update();
    }

    public boolean remove(int id) {
        return jdbc.sql("delete from outlet_guide where id = :id").param("id", id).update() == 1;
    }

    public void empty() {
        jdbc.sql("truncate table outlet_guide restart identity").update();
    }
}
