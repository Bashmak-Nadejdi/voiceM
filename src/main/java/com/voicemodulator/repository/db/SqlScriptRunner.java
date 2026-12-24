package com.voicemodulator.repository.db;

import com.voicemodulator.exception.DatabaseException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Loads a SQL script from the classpath and executes it statement by statement.
 * The splitter understands {@code --} and {@code /* *}{@code /} comments and
 * quoted strings/identifiers, so semicolons inside them are safe.
 * Not supported: trigger bodies (BEGIN ... END) — keep those in separate scripts if ever needed.
 */
public final class SqlScriptRunner {

    private SqlScriptRunner() {
    }

    public static void runResource(Connection connection, String resourcePath) throws SQLException {
        List<String> statements = parse(loadResource(resourcePath));
        try (Statement st = connection.createStatement()) {
            for (String sql : statements) {
                try {
                    st.execute(sql);
                } catch (SQLException e) {
                    throw new SQLException("Error in " + resourcePath + " executing: " + abbreviate(sql)
                            + " -> " + e.getMessage(), e.getSQLState(), e.getErrorCode(), e);
                }
            }
        }
    }

    public static String loadResource(String resourcePath) {
        try (InputStream in = SqlScriptRunner.class.getClassLoader().getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new DatabaseException("SQL script not found on classpath: " + resourcePath);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new DatabaseException("Cannot read SQL script " + resourcePath, e);
        }
    }

    /** Splits a script into individual statements, stripping comments. */
    public static List<String> parse(String script) {
        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int n = script.length();
        int i = 0;
        while (i < n) {
            char ch = script.charAt(i);
            char next = i + 1 < n ? script.charAt(i + 1) : '\0';

            if (ch == '-' && next == '-') {                 // line comment
                int end = script.indexOf('\n', i);
                i = end < 0 ? n : end;
                continue;
            }
            if (ch == '/' && next == '*') {                 // block comment
                int end = script.indexOf("*/", i + 2);
                i = end < 0 ? n : end + 2;
                current.append(' ');
                continue;
            }
            if (ch == '\'' || ch == '"') {                  // quoted literal / identifier
                int j = i + 1;
                while (j < n) {
                    if (script.charAt(j) == ch) {
                        if (j + 1 < n && script.charAt(j + 1) == ch) { // escaped '' or ""
                            j += 2;
                            continue;
                        }
                        break;
                    }
                    j++;
                }
                int end = Math.min(j + 1, n);
                current.append(script, i, end);
                i = end;
                continue;
            }
            if (ch == ';') {
                addIfNotBlank(statements, current);
                current.setLength(0);
                i++;
                continue;
            }
            current.append(ch);
            i++;
        }
        addIfNotBlank(statements, current);
        return statements;
    }

    private static void addIfNotBlank(List<String> statements, StringBuilder sb) {
        String s = sb.toString().strip();
        if (!s.isEmpty()) {
            statements.add(s);
        }
    }

    private static String abbreviate(String sql) {
        String oneLine = sql.replaceAll("\\s+", " ");
        return oneLine.length() > 120 ? oneLine.substring(0, 117) + "..." : oneLine;
    }
}
