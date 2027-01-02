package com.sunsetbeach.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * {@link LoginAttemptLimiter}'s "this account has signed in from here", kept across a restart. Only a hash is stored.
 * A database failure never decides a sign-in: the address then counts as unknown, and nothing is remembered.
 */
@Component
public class KnownLoginAddresses {

    private static final Logger log = LoggerFactory.getLogger(KnownLoginAddresses.class);

    private final JdbcTemplate jdbc;

    public KnownLoginAddresses(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** When this pair last signed in, or null. */
    Instant lastSuccess(String scope, String pair) {
        try {
            return jdbc.query("SELECT \"lastSuccessAt\" FROM \"KnownLoginAddress\" WHERE \"pair\" = ?",
                    rs -> rs.next() ? rs.getObject(1, LocalDateTime.class).toInstant(ZoneOffset.UTC) : null, hash(scope, pair));
        } catch (DataAccessException e) {
            log.warn("Known sign-in addresses could not be read: {}", e.getClass().getSimpleName());
            return null;
        }
    }

    void remember(String scope, String pair, Instant at) {
        try {
            jdbc.update("INSERT INTO \"KnownLoginAddress\" (\"pair\", \"lastSuccessAt\") VALUES (?, ?) "
                            + "ON CONFLICT (\"pair\") DO UPDATE SET \"lastSuccessAt\" = EXCLUDED.\"lastSuccessAt\"",
                    hash(scope, pair), LocalDateTime.ofInstant(at, ZoneOffset.UTC));
        } catch (DataAccessException e) {
            log.warn("A sign-in address could not be remembered: {}", e.getClass().getSimpleName());
        }
    }

    void forgetBefore(Instant cutoff) {
        try {
            jdbc.update("DELETE FROM \"KnownLoginAddress\" WHERE \"lastSuccessAt\" < ?", LocalDateTime.ofInstant(cutoff, ZoneOffset.UTC));
        } catch (DataAccessException e) {
            log.warn("Old sign-in addresses could not be removed: {}", e.getClass().getSimpleName());
        }
    }

    private static String hash(String scope, String pair) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest((scope + "|" + pair).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
