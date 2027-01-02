package com.sunsetbeach.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * A named lock held until the caller's transaction ends (PostgreSQL's transaction-scoped advisory lock), for a
 * check-then-write no constraint can express - a name that must be free where old data already repeats names, or
 * "replace this person's day". Call it before the check, inside the transaction that writes.
 */
@Component
public class TransactionLock {

    private final JdbcTemplate jdbc;

    public TransactionLock(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void hold(String name) {
        jdbc.query("SELECT pg_advisory_xact_lock(hashtext(?))", rs -> { }, name);
    }
}
