package com.homeification.repository.sales;

import com.homeification.model.sales.Customer;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Sales and Marketing's customers. */
@Repository
public class CustomerRepository {

    private static final String CUSTOMER = "select id, first_name, last_name, phone, email from customers ";

    private final JdbcClient jdbc;

    public CustomerRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Customer customer(ResultSet rs, int n) throws SQLException {
        return new Customer(rs.getLong("id"), rs.getString("first_name"), rs.getString("last_name"),
                rs.getString("phone"), rs.getString("email"));
    }

    public Optional<Customer> byId(long id) {
        return jdbc.sql(CUSTOMER + "where id = :id").param("id", id).query(CustomerRepository::customer).optional();
    }

    public Optional<Customer> byEmail(String email) {
        return jdbc.sql(CUSTOMER + "where lower(email) = lower(:email)")
                .param("email", email).query(CustomerRepository::customer).optional();
    }

    public Optional<Customer> byPhone(String phone) {
        return jdbc.sql(CUSTOMER + "where phone = :phone")
                .param("phone", phone).query(CustomerRepository::customer).optional();
    }

    /**
     * Saves a new customer, and returns their number. If someone with this email address or phone
     * number was saved at the same moment, the database refuses the second one, and nothing is returned.
     */
    public Optional<Long> addIfNew(String firstName, String lastName, String phone, String email) {
        return jdbc.sql("""
                insert into customers (first_name, last_name, phone, email)
                values (:first, :last, :phone, :email)
                on conflict do nothing
                returning id
                """)
                .param("first", firstName).param("last", lastName).param("phone", phone).param("email", email)
                .query(Long.class).optional();
    }

    /** Holds the customer's row until this piece of work is saved, so two requests can't arrive at once. */
    public void hold(long id) {
        jdbc.sql("select id from customers where id = :id for no key update").param("id", id).query(Long.class).single();
    }
}
