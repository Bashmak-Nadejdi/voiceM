package com.voicemodulator.repository.db;

import com.voicemodulator.config.AppConfig;
import com.voicemodulator.exception.DatabaseException;
import com.voicemodulator.model.UserProfile;
import com.voicemodulator.repository.Database;
import com.voicemodulator.testutil.TestSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SchemaAndConnectionTest {

    @TempDir
    Path dir;

    @Test
    void createsDirectoriesSchemaAndSeedsPresets() {
        Path dbFile = dir.resolve("nested/deeper/app.db");
        Properties p = new Properties();
        p.setProperty(AppConfig.KEY_DB_URL, "jdbc:sqlite:" + dbFile);
        Database db = Database.open(AppConfig.of(p));

        assertTrue(Files.exists(dbFile));
        assertEquals(26, db.presets().countBuiltIn());
        assertEquals(SchemaInitializer.latestVersion(),
                new SchemaInitializer(db.connections(), false).currentVersion());
    }

    @Test
    void reopeningIsIdempotent() {
        TestSupport.openDatabase(dir);
        Database again = TestSupport.openDatabase(dir);
        assertEquals(26, again.presets().countBuiltIn(), "seed must not duplicate presets");
        assertEquals(SchemaInitializer.latestVersion(),
                new JdbcHelper(again.connections()).queryLong("SELECT COUNT(*) FROM schema_version"));
    }

    @Test
    void seedingCanBeDisabled() {
        Database db = Database.open(TestSupport.config(dir, false));
        assertEquals(0, db.presets().countBuiltIn());
    }

    @Test
    void foreignKeysAreEnforced() {
        Database db = TestSupport.openDatabase(dir);
        JdbcHelper jdbc = new JdbcHelper(db.connections());
        assertThrows(DatabaseException.class, () ->
                jdbc.update("INSERT INTO soundboard_items (profile_id, name, file_path, created_at) VALUES (999, 'x', 'y', 0)"));
    }

    @Test
    void transactionCommitsAndRollsBack() {
        Database db = TestSupport.openDatabase(dir);
        ConnectionManager cm = db.connections();

        cm.runInTransaction(() -> db.profiles().save(new UserProfile("Committed")));
        assertTrue(db.profiles().findByName("Committed").isPresent());

        assertThrows(IllegalStateException.class, () -> cm.runInTransaction(() -> {
            db.profiles().save(new UserProfile("RolledBack"));
            throw new IllegalStateException("boom");
        }));
        assertTrue(db.profiles().findByName("RolledBack").isEmpty());
        assertFalse(cm.isInTransaction(), "thread-bound connection must be released");
    }

    @Test
    void nestedTransactionJoinsOuterOne() {
        Database db = TestSupport.openDatabase(dir);
        ConnectionManager cm = db.connections();
        assertThrows(IllegalStateException.class, () -> cm.runInTransaction(() -> {
            cm.runInTransaction(() -> db.profiles().save(new UserProfile("Inner")));
            throw new IllegalStateException("outer fails");
        }));
        assertTrue(db.profiles().findByName("Inner").isEmpty(), "inner work rolls back with the outer transaction");
    }

    @Test
    void unsupportedJdbcUrlIsRejected() {
        assertThrows(DatabaseException.class, () -> new ConnectionManager("jdbc:unknown:foo", null, null));
    }
}
