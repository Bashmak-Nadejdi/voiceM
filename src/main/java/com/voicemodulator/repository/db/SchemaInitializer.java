package com.voicemodulator.repository.db;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Statement;
import java.time.Instant;
import java.util.List;

/**
 * Creates and upgrades the database schema on startup.
 * <p>
 * Versioned migrations ({@code V<n>__<description>.sql}) are applied in order,
 * each inside its own transaction, and recorded in {@code schema_version}.
 * Already-applied versions are skipped, so calling {@link #initialize()} on
 * every start is safe. To evolve the schema, add a new script and register it
 * in {@link #MIGRATIONS} — never edit an applied one.
 */
public class SchemaInitializer {

    private static final Logger log = LoggerFactory.getLogger(SchemaInitializer.class);

    /** A schema migration step. */
    public record Migration(int version, String fileName) {
    }

    static final List<Migration> MIGRATIONS = List.of(
            new Migration(1, "V1__initial_schema.sql"),
            new Migration(2, "V2__tone_and_modulation_effects.sql"),
            new Migration(3, "V3__voice_character.sql"),
            new Migration(4, "V4__harmony_flanger_line_noise.sql"),
            new Migration(5, "V5__account.sql")
    );

    static final String SEED_PRESETS_SCRIPT = "seed_default_presets.sql";

    private final ConnectionManager connections;
    private final JdbcHelper jdbc;
    private final boolean seedDefaultPresets;

    public SchemaInitializer(ConnectionManager connections, boolean seedDefaultPresets) {
        this.connections = connections;
        this.jdbc = new JdbcHelper(connections);
        this.seedDefaultPresets = seedDefaultPresets;
    }

    /** Applies pending migrations and seeds built-in presets if needed. */
    public void initialize() {
        createVersionTable();
        int current = currentVersion();
        for (Migration m : MIGRATIONS) {
            if (m.version() > current) {
                apply(m);
            }
        }
        if (seedDefaultPresets) {
            syncBuiltInPresets();
        }
        log.info("Database schema is at version {}", currentVersion());
    }

    public int currentVersion() {
        return (int) jdbc.queryLong("SELECT COALESCE(MAX(version), 0) FROM schema_version");
    }

    public static int latestVersion() {
        return MIGRATIONS.get(MIGRATIONS.size() - 1).version();
    }

    private void createVersionTable() {
        connections.withConnection(c -> {
            try (Statement st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS schema_version ("
                        + "version INTEGER PRIMARY KEY, "
                        + "script TEXT NOT NULL, "
                        + "applied_at INTEGER NOT NULL)");
            }
            return null;
        });
    }

    private void apply(Migration m) {
        String path = connections.dialect().scriptPath(m.fileName());
        log.info("Applying migration V{} ({})", m.version(), path);
        // Script and version record commit atomically (SQLite supports transactional DDL).
        connections.runInTransaction(() -> {
            connections.withConnection(c -> {
                SqlScriptRunner.runResource(c, path);
                return null;
            });
            jdbc.update("INSERT INTO schema_version (version, script, applied_at) VALUES (?, ?, ?)",
                    m.version(), m.fileName(), Instant.now());
        });
    }

    /** Inserts missing built-in presets and refreshes existing ones (idempotent, runs on every start). */
    private void syncBuiltInPresets() {
        long before = jdbc.queryLong("SELECT COUNT(*) FROM voice_presets WHERE is_built_in = 1");
        String path = connections.dialect().scriptPath(SEED_PRESETS_SCRIPT);
        connections.runInTransaction(() -> connections.withConnection(c -> {
            SqlScriptRunner.runResource(c, path);
            return null;
        }));
        long after = jdbc.queryLong("SELECT COUNT(*) FROM voice_presets WHERE is_built_in = 1");
        if (after != before) {
            log.info("Built-in voice presets: {} -> {}", before, after);
        }
    }
}
