package com.homeification.model.product;

import java.util.List;

/** The outlet guide: three columns, each with its machines and the one rule we follow for them. */
public record OutletGuide(List<Column> columns) {

    public record Column(String behaviour, String rule, List<Machine> machines) {
    }

    public record Machine(int id, String name) {
    }
}
