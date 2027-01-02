package com.homeification.repository.product;

import com.homeification.model.product.PriceGuide.Piece;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Product and Services' price guide. */
@Repository
public class PriceGuideRepository {

    private static final String PIECE = "select id, key, name, unit, price_cents, sold from price_guide ";

    private final JdbcClient jdbc;

    public PriceGuideRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Piece piece(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new Piece(rs.getInt("id"), rs.getString("key"), rs.getString("name"), rs.getString("unit"),
                rs.getLong("price_cents"), rs.getBoolean("sold"));
    }

    public List<Piece> all() {
        return jdbc.sql(PIECE + "order by position, id").query(PriceGuideRepository::piece).list();
    }

    public Optional<Piece> byId(int id) {
        return jdbc.sql(PIECE + "where id = :id").param("id", id).query(PriceGuideRepository::piece).optional();
    }

    /** The smart device with this name, whatever its capitals, or nothing. */
    public Optional<Piece> byName(String name) {
        return jdbc.sql(PIECE + "where lower(name) = lower(:name)").param("name", name)
                .query(PriceGuideRepository::piece).optional();
    }

    public boolean keyIsTaken(String key) {
        return jdbc.sql("select count(*) from price_guide where key = :key").param("key", key).query(Integer.class)
                .single() > 0;
    }

    /** Adds a smart device at the end of the guide. If another has this name or key already, nothing is added. */
    public boolean add(String key, String name, String unit, long priceCents) {
        return jdbc.sql("""
                insert into price_guide (key, name, unit, price_cents, position)
                values (:key, :name, :unit, :price, (select coalesce(max(position), 0) + 1 from price_guide))
                on conflict do nothing
                """)
                .param("key", key).param("name", name).param("unit", unit).param("price", priceCents).update() == 1;
    }

    public void change(int id, String name, String unit, long priceCents, boolean sold) {
        jdbc.sql("update price_guide set name = :name, unit = :unit, price_cents = :price, sold = :sold where id = :id")
                .param("name", name).param("unit", unit).param("price", priceCents).param("sold", sold).param("id", id)
                .update();
    }

    /** Empties the guide. Quotes point to its smart devices, so this works only once the quotes are gone. */
    public void empty() {
        jdbc.sql("delete from price_guide").update();
        jdbc.sql("alter table price_guide alter column id restart with 1").update();
    }
}
