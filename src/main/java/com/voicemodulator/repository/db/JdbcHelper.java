package com.voicemodulator.repository.db;

import com.voicemodulator.exception.DatabaseException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Thin JDBC convenience layer used by repositories: parameter binding,
 * row mapping, generated keys and type conversions (Instant ↔ epoch millis,
 * enum ↔ name, nullable numbers).
 */
public class JdbcHelper {

    private final ConnectionManager connections;

    public JdbcHelper(ConnectionManager connections) {
        this.connections = connections;
    }

    public ConnectionManager connections() {
        return connections;
    }

    public <T> List<T> query(String sql, RowMapper<T> mapper, Object... params) {
        return connections.withConnection(c -> {
            try (PreparedStatement ps = prepare(c, sql, false, params);
                 ResultSet rs = ps.executeQuery()) {
                List<T> result = new ArrayList<>();
                while (rs.next()) {
                    result.add(mapper.map(rs));
                }
                return result;
            }
        });
    }

    public <T> Optional<T> queryOne(String sql, RowMapper<T> mapper, Object... params) {
        List<T> rows = query(sql, mapper, params);
        if (rows.size() > 1) {
            throw new DatabaseException("Expected at most one row but got " + rows.size() + " for: " + sql);
        }
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    /** Runs a query returning a single numeric value (COUNT, MAX...); NULL becomes 0. */
    public long queryLong(String sql, Object... params) {
        return queryOne(sql, rs -> rs.getLong(1), params).orElse(0L);
    }

    /** INSERT/UPDATE/DELETE; returns the number of affected rows. */
    public int update(String sql, Object... params) {
        return connections.withConnection(c -> {
            try (PreparedStatement ps = prepare(c, sql, false, params)) {
                return ps.executeUpdate();
            }
        });
    }

    /** INSERT returning the generated primary key. */
    public long insert(String sql, Object... params) {
        return connections.withConnection(c -> {
            try (PreparedStatement ps = prepare(c, sql, true, params)) {
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new DatabaseException("No generated key returned for: " + sql);
                    }
                    return keys.getLong(1);
                }
            }
        });
    }

    private static PreparedStatement prepare(Connection c, String sql, boolean returnKeys, Object... params)
            throws SQLException {
        PreparedStatement ps = returnKeys
                ? c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)
                : c.prepareStatement(sql);
        try {
            bind(ps, params);
            return ps;
        } catch (SQLException | RuntimeException e) {
            ps.close();
            throw e;
        }
    }

    static void bind(PreparedStatement ps, Object... params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            Object p = params[i];
            int idx = i + 1;
            if (p == null) {
                ps.setNull(idx, Types.NULL);
            } else if (p instanceof Instant instant) {
                ps.setLong(idx, instant.toEpochMilli());
            } else if (p instanceof Enum<?> e) {
                ps.setString(idx, e.name());
            } else if (p instanceof Boolean b) {
                ps.setInt(idx, b ? 1 : 0);
            } else {
                ps.setObject(idx, p);
            }
        }
    }

    // ---- ResultSet helpers ----

    public static Long getNullableLong(ResultSet rs, String column) throws SQLException {
        long v = rs.getLong(column);
        return rs.wasNull() ? null : v;
    }

    public static Instant getInstant(ResultSet rs, String column) throws SQLException {
        long v = rs.getLong(column);
        return rs.wasNull() ? null : Instant.ofEpochMilli(v);
    }

    public static boolean getBool(ResultSet rs, String column) throws SQLException {
        return rs.getInt(column) != 0;
    }
}
