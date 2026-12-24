package com.voicemodulator.repository.db;

import com.voicemodulator.exception.ValidationException;
import com.voicemodulator.model.UserProfile;
import com.voicemodulator.repository.Database;
import com.voicemodulator.testutil.TestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BackupServiceTest {

    @TempDir
    Path dir;

    private Database db;
    private JdbcHelper jdbc;
    private BackupService backups;
    private Path backup;

    @BeforeEach
    void open() {
        db = TestSupport.openDatabase(dir);
        jdbc = new JdbcHelper(db.connections());
        backups = new BackupService(db.connections());
        backup = dir.resolve("копия 1.vmbackup");
    }

    private void addAccount() {
        jdbc.update("INSERT INTO account (id, username, password_hash, hash_salt, key_salt, iterations, created_at) "
                + "VALUES (1, 'anna', x'01', x'02', x'03', 1, 0)");
    }

    @Test
    void restoresBackedUpDataAndKeepsReplacedDatabase() {
        addAccount();
        db.profiles().save(new UserProfile("Before"));
        backups.backup(backup);
        backups.backup(backup); // overwriting an existing backup works
        db.profiles().save(new UserProfile("After"));

        backups.verify(backup);
        Path safety = backups.restore(backup);

        assertTrue(db.profiles().findByName("Before").isPresent());
        assertFalse(db.profiles().findByName("After").isPresent());
        assertEquals(1, new JdbcHelper(new ConnectionManager("jdbc:sqlite:" + safety, null, null))
                .queryLong("SELECT COUNT(*) FROM user_profiles WHERE name = 'After'"));
    }

    @Test
    void rejectsForeignDamagedAndNewerFilesWithoutTouchingTheDatabase() throws Exception {
        addAccount();
        Path database = dir.resolve("test.db");
        byte[] before = Files.readAllBytes(database);

        Files.writeString(backup, "not a database at all");
        assertRejected();

        backups.backup(backup);
        JdbcHelper copy = new JdbcHelper(new ConnectionManager("jdbc:sqlite:" + backup, null, null));
        copy.update("INSERT INTO schema_version (version, script, applied_at) VALUES (999, 'future', 0)");
        assertRejected();

        backups.backup(backup);
        copy.update("DELETE FROM account");
        assertRejected();

        backups.backup(backup);
        copy.update("CREATE TRIGGER evil AFTER INSERT ON user_profiles BEGIN DELETE FROM account; END");
        assertRejected();

        backups.backup(backup);
        byte[] bytes = Files.readAllBytes(backup);
        Files.write(backup, java.util.Arrays.copyOf(bytes, bytes.length / 2));
        assertRejected();

        assertThrows(ValidationException.class, () -> backups.restore(dir.resolve("missing.vmbackup")));
        assertArrayEquals(before, Files.readAllBytes(database));
        try (var files = Files.list(dir)) {
            assertTrue(files.noneMatch(f -> f.toString().endsWith(".tmp")), "temporary files must be removed");
        }
    }

    private void assertRejected() {
        assertThrows(ValidationException.class, () -> backups.verify(backup));
        assertThrows(ValidationException.class, () -> backups.restore(backup));
    }

    @Test
    void refusesTheLiveDatabaseAsTargetOrSource() {
        Path live = dir.resolve("test.db");
        assertThrows(ValidationException.class, () -> backups.backup(live));
        assertThrows(ValidationException.class, () -> backups.restore(live));
    }
}