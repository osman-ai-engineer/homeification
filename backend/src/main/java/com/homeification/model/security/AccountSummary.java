package com.homeification.model.security;

/**
 * One line of the admin's list of accounts. Never the password.
 * `pausedUntil` is filled while sign-in is paused after five wrong passwords, and `signedIn` is how
 * many sessions of this account are running.
 */
public record AccountSummary(long id, String email, String name, String kind, String roles, boolean open,
        boolean shownOnSignIn, java.time.OffsetDateTime pausedUntil, int signedIn) {
}
