package com.homeification.model.people;

/** A department: its key in addresses, its name, and its place in the order. */
public record DepartmentView(String key, String name, int position) {
}
