package com.voicemodulator.repository.db;

import java.sql.SQLException;

/** A function that may throw {@link SQLException}; used for JDBC callbacks. */
@FunctionalInterface
public interface SqlFunction<T, R> {
    R apply(T input) throws SQLException;
}
