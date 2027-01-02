package com.homeification.repository.customerservice;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads Customer Service's list of zip codes we serve, and saves the ones we don't serve yet. */
@Repository
public class ServiceAreaRepository {

    private final JdbcClient jdbc;

    public ServiceAreaRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public boolean serves(String zipCode) {
        return jdbc.sql("select exists (select 1 from service_area where zip_code = :zip)")
                .param("zip", zipCode).query(Boolean.class).single();
    }

    /** Someone outside our area asked. We save only the zip code, so we can see where to go next. */
    public void addOutside(String zipCode, java.time.OffsetDateTime askedAt) {
        jdbc.sql("insert into outside_area (zip_code, asked_at) values (:zip, :at)")
                .param("zip", zipCode).param("at", askedAt).update();
    }
}
