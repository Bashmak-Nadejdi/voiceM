package com.voicemodulator.repository.db;

import com.voicemodulator.exception.DatabaseException;

/**
 * Supported database dialects. Each dialect has its own folder of SQL scripts
 * ({@code db/<folder>/}) with identical migration version numbers.
 * To add e.g. PostgreSQL: add a constant here, its JDBC driver to the pom,
 * and {@code db/postgresql/V1__initial_schema.sql}.
 */
public enum DatabaseDialect {
    SQLITE("jdbc:sqlite:", "sqlite");

    private final String urlPrefix;
    private final String scriptFolder;

    DatabaseDialect(String urlPrefix, String scriptFolder) {
        this.urlPrefix = urlPrefix;
        this.scriptFolder = scriptFolder;
    }

    public String scriptPath(String fileName) {
        return "db/" + scriptFolder + "/" + fileName;
    }

    public String urlPrefix() {
        return urlPrefix;
    }

    public static DatabaseDialect fromUrl(String jdbcUrl) {
        for (DatabaseDialect d : values()) {
            if (jdbcUrl != null && jdbcUrl.startsWith(d.urlPrefix)) {
                return d;
            }
        }
        throw new DatabaseException("Unsupported JDBC URL (no dialect registered): " + jdbcUrl);
    }
}
