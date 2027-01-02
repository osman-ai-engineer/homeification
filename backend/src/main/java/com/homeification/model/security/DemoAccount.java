package com.homeification.model.security;

/**
 * A button on the sign-in page. `department` and `departmentKey` are the department of the
 * role the account's person fills today, so the page can put the button under it. A customer has none.
 */
public record DemoAccount(String key, String label, String opens, String department, String departmentKey) {
}
