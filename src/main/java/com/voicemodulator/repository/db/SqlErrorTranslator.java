package com.voicemodulator.repository.db;

import com.voicemodulator.exception.DatabaseException;
import com.voicemodulator.exception.DuplicateEntityException;
import com.voicemodulator.exception.VoiceModException;

import java.sql.SQLException;

/**
 * Converts {@link SQLException}s into domain exceptions so JDBC types never
 * leak out of the repository layer.
 */
public final class SqlErrorTranslator {

    private SqlErrorTranslator() {
    }

    public static VoiceModException translate(String context, SQLException e) {
        if (isUniqueViolation(e)) {
            return new DuplicateEntityException(context + ": duplicate value (" + e.getMessage() + ")", e);
        }
        return new DatabaseException(context + ": " + e.getMessage(), e);
    }

    static boolean isUniqueViolation(SQLException e) {
        // 23505 = standard SQLSTATE for unique violation (PostgreSQL, H2...);
        // the SQLite driver reports it only in the message.
        String msg = e.getMessage();
        return "23505".equals(e.getSQLState())
                || (msg != null && (msg.contains("UNIQUE constraint failed") || msg.contains("PRIMARY KEY constraint failed")));
    }
}
