package com.homeification.repository.sales;

import com.homeification.model.sales.Home;
import com.homeification.model.sales.HomeCheck.CheckRoom;
import com.homeification.model.sales.Room;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Sales and Marketing's homes, and their rooms. */
@Repository
public class HomeRepository {

    private static final String HOME = "select id, address, zip_code, owns_or_rents, kind from homes ";

    private final JdbcClient jdbc;

    public HomeRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long add(long customerId, String zipCode) {
        return jdbc.sql("insert into homes (customer_id, zip_code) values (:customer, :zip) returning id")
                .param("customer", customerId).param("zip", zipCode).query(Long.class).single();
    }

    /** A customer's homes, oldest first, without their rooms. */
    public List<Home> ofCustomer(long customerId) {
        return jdbc.sql(HOME + "where customer_id = :customer order by id")
                .param("customer", customerId)
                .query((rs, n) -> new Home(rs.getLong("id"), rs.getString("address"), rs.getString("zip_code"),
                        rs.getString("owns_or_rents"), rs.getString("kind"), List.of()))
                .list();
    }

    public Optional<Home> byId(long homeId) {
        return jdbc.sql(HOME + "where id = :id").param("id", homeId)
                .query((rs, n) -> new Home(rs.getLong("id"), rs.getString("address"), rs.getString("zip_code"),
                        rs.getString("owns_or_rents"), rs.getString("kind"), List.of()))
                .optional();
    }

    /**
     * What the first call adds to a home. The address may stay empty until the customer signs. An
     * address we have from an earlier request stays when none is given.
     */
    public void describe(long homeId, String ownsOrRents, String address, String kind) {
        jdbc.sql("update homes set owns_or_rents = :owns, address = coalesce(:address, address), kind = :kind where id = :id")
                .param("owns", ownsOrRents).param("address", address).param("kind", kind).param("id", homeId)
                .update();
    }

    /** The address the customer gives when they sign, if we didn't have it yet. */
    public void address(long homeId, String address) {
        jdbc.sql("update homes set address = :address where id = :id").param("address", address).param("id", homeId)
                .update();
    }

    /**
     * Sets a home's rooms to these names: first the rooms inside, then what is outside. A home may have
     * rooms from an earlier request. One with the same name stays, with what was counted in it. One that
     * isn't named any more goes, unless we installed something there: then it stays, after the others.
     */
    public void rooms(long homeId, List<String> inside, List<String> outside) {
        // Two rooms can't have the same position, so the ones we know make way first.
        jdbc.sql("update rooms set position = position + 1000 where home_id = :home").param("home", homeId).update();
        int position = 0;
        for (String name : inside) {
            placeRoom(homeId, ++position, name, false);
        }
        for (String name : outside) {
            placeRoom(homeId, ++position, name, true);
        }
        jdbc.sql("""
                delete from rooms m where m.home_id = :home and m.position > 1000
                  and not exists (select 1 from pieces p where p.room_id = m.id)
                  and not exists (select 1 from extras e where e.room_id = m.id)
                """)
                .param("home", homeId).update();
        jdbc.sql("""
                update rooms set position = position - 1000 + :named, added = false, asked_again = null
                where home_id = :home and position > 1000
                """)
                .param("named", position).param("home", homeId).update();
    }

    private void placeRoom(long homeId, int position, String name, boolean outside) {
        int known = jdbc.sql("""
                update rooms set position = :position, name = :name, outside = :outside, added = false, asked_again = null
                where home_id = :home and lower(name) = lower(:name)
                """)
                .param("position", position).param("name", name).param("outside", outside).param("home", homeId).update();
        if (known > 0) {
            return;
        }
        jdbc.sql("insert into rooms (home_id, position, name, outside) values (:home, :position, :name, :outside)")
                .param("home", homeId).param("position", position).param("name", name).param("outside", outside)
                .update();
    }

    // ------------------------------------------------------------------ step 4: the customer's list

    /**
     * The rooms of a home as the list needs them, the rooms inside first: with what we asked for
     * again, and the outlets for an electrician.
     */
    public List<CheckRoom> listOf(long homeId) {
        return jdbc.sql("""
                select id, name, outside, outlets, lights, plugged_in, to_control, added, asked_again,
                       for_electrician, for_electrician_why
                from rooms where home_id = :home order by outside, position
                """)
                .param("home", homeId)
                .query((rs, n) -> new CheckRoom(rs.getLong("id"), rs.getString("name"), rs.getBoolean("outside"),
                        (Integer) rs.getObject("outlets"), (Integer) rs.getObject("lights"),
                        rs.getString("plugged_in"), rs.getString("to_control"), rs.getBoolean("added"),
                        rs.getString("asked_again"), rs.getInt("for_electrician"), rs.getString("for_electrician_why")))
                .list();
    }

    /**
     * Saves what was counted in a room. Counting a room again answers what we asked for again.
     * Outlets that needed an electrician are forgotten when the room no longer has that many.
     */
    public void count(long roomId, Integer outlets, Integer lights, String pluggedIn, String toControl) {
        jdbc.sql("""
                update rooms set outlets = :outlets, lights = :lights, plugged_in = :plugged, to_control = :control,
                       for_electrician = case when for_electrician <= coalesce(:outlets, 0) then for_electrician else 0 end,
                       for_electrician_why = case when for_electrician <= coalesce(:outlets, 0) then for_electrician_why end
                where id = :id
                """)
                .param("outlets", outlets, java.sql.Types.INTEGER).param("lights", lights, java.sql.Types.INTEGER)
                .param("plugged", pluggedIn).param("control", toControl).param("id", roomId).update();
    }

    /** Adds a room that was missing from the list, at its end. */
    public long addRoom(long homeId, String name, boolean outside, Integer outlets, Integer lights, String pluggedIn,
            String toControl) {
        return jdbc.sql("""
                insert into rooms (home_id, position, name, outside, outlets, lights, plugged_in, to_control, added)
                values (:home, (select coalesce(max(position), 0) + 1 from rooms where home_id = :home), :name, :outside,
                        :outlets, :lights, :plugged, :control, true)
                returning id
                """)
                .param("home", homeId).param("name", name).param("outside", outside)
                .param("outlets", outlets, java.sql.Types.INTEGER).param("lights", lights, java.sql.Types.INTEGER)
                .param("plugged", pluggedIn).param("control", toControl).query(Long.class).single();
    }

    /** Takes a room off the list. Only a room that was added after the first call can go. */
    public void removeAddedRoom(long roomId) {
        jdbc.sql("delete from rooms where id = :id and added").param("id", roomId).update();
    }

    /** What we asked for again about a room. Nothing takes the question away. */
    public void askAgain(long roomId, String what) {
        jdbc.sql("update rooms set asked_again = :what where id = :id").param("what", what).param("id", roomId).update();
    }

    /** Once the list is sent again, what we asked for is answered. */
    public void answeredAll(long homeId) {
        jdbc.sql("update rooms set asked_again = null where home_id = :home").param("home", homeId).update();
    }

    /** How many outlets of a room need a licensed electrician first, and why. Zero takes the mark away. */
    public void forElectrician(long roomId, int outlets, String why) {
        jdbc.sql("update rooms set for_electrician = :outlets, for_electrician_why = :why where id = :id")
                .param("outlets", outlets).param("why", outlets == 0 ? null : why).param("id", roomId).update();
    }

    public List<Room> roomsOf(long homeId) {
        return jdbc.sql("""
                select id, name, outside, outlets, lights, plugged_in, to_control
                from rooms where home_id = :home order by position
                """)
                .param("home", homeId)
                .query((rs, n) -> new Room(rs.getLong("id"), rs.getString("name"), rs.getBoolean("outside"),
                        (Integer) rs.getObject("outlets"), (Integer) rs.getObject("lights"),
                        rs.getString("plugged_in"), rs.getString("to_control")))
                .list();
    }
}
