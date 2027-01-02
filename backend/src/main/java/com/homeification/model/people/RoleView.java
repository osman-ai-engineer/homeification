package com.homeification.model.people;

/** A role someone fills: its title, and where it sits in the company. */
public record RoleView(String key, String title, String genericRole, String team, String department, String departmentKey) {
}
