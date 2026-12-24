package com.voicemodulator.repository.jdbc;

import com.voicemodulator.repository.db.JdbcHelper;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** Shared plumbing for JDBC repositories. */
abstract class AbstractJdbcRepository {

    protected final JdbcHelper jdbc;
    private final Clock clock;

    protected AbstractJdbcRepository(JdbcHelper jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Current time truncated to millis — the precision stored in the DB, so round-trips compare equal. */
    protected Instant now() {
        return Instant.now(clock).truncatedTo(ChronoUnit.MILLIS);
    }
}
