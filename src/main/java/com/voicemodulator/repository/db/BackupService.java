package com.voicemodulator.repository.db;

import com.voicemodulator.exception.DatabaseException;
import com.voicemodulator.exception.ValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Backup and restore of the whole database file.
 * <p>
 * Encrypted columns stay encrypted in the backup, and the account is part of it, so a restored
 * database opens with the password that was valid when the backup was made.
 */
public final class BackupService {

    private static final Logger log = LoggerFactory.getLogger(BackupService.class);
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");

    private final ConnectionManager connections;
    private final Path database;

    public BackupService(ConnectionManager connections) {
        this.connections = connections;
        this.database = connections.databaseFile()
                .orElseThrow(() -> new DatabaseException("Резервная копия возможна только для базы в файле"));
    }

    /** Writes a consistent copy to {@code target}, replacing an existing file only once the copy is complete. */
    public void backup(Path target) {
        Path file = target.toAbsolutePath().normalize();
        rejectLiveDatabase(file);
        Path temp = null;
        try {
            temp = Files.createTempFile(file.getParent(), "voicemod-", ".tmp");
            Files.delete(temp); // VACUUM INTO wants a file that does not exist yet
            vacuumInto(temp);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            log.info("Backup written");
        } catch (IOException e) {
            throw new DatabaseException("Не удалось сохранить копию в " + file, e);
        } finally {
            deleteQuietly(temp);
        }
    }

    /**
     * Replaces the database with a backup. Nothing may use the database meanwhile: close the core first.
     * The backup is checked before anything is touched, and the current database is kept next to it.
     *
     * @return the safety copy of the database that was replaced
     */
    public Path restore(Path source) {
        Path file = source.toAbsolutePath().normalize();
        if (!Files.isRegularFile(file)) {
            throw new ValidationException("Файл копии не найден: " + file);
        }
        rejectLiveDatabase(file);
        Path temp = null;
        try {
            temp = Files.createTempFile(database.getParent(), "restore-", ".tmp");
            Files.copy(file, temp, StandardCopyOption.REPLACE_EXISTING);
            checkBackup(temp);
            Path safety = database.resolveSibling("before-restore-" + LocalDateTime.now().format(STAMP) + ".db");
            vacuumInto(safety);
            Files.move(temp, database, StandardCopyOption.REPLACE_EXISTING);
            log.info("Database restored, previous one kept as {}", safety.getFileName());
            return safety;
        } catch (IOException e) {
            throw new DatabaseException("Не удалось восстановить базу", e);
        } finally {
            deleteQuietly(temp);
        }
    }

    /** Checks a backup without changing anything. */
    public void verify(Path source) {
        if (!Files.isRegularFile(source)) {
            throw new ValidationException("Файл копии не найден: " + source);
        }
        Path temp = null;
        try {
            temp = Files.createTempFile(database.getParent(), "verify-", ".tmp");
            Files.copy(source, temp, StandardCopyOption.REPLACE_EXISTING);
            checkBackup(temp);
        } catch (IOException e) {
            throw new DatabaseException("Не удалось прочитать файл копии", e);
        } finally {
            deleteQuietly(temp);
        }
    }

    private void vacuumInto(Path target) {
        connections.withConnection(c -> {
            try (PreparedStatement ps = c.prepareStatement("VACUUM INTO ?")) {
                ps.setString(1, target.toString());
                ps.execute();
            }
            return null;
        });
    }

    private static void checkBackup(Path file) {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + file);
             Statement st = c.createStatement()) {
            if (!"ok".equals(text(st, "PRAGMA integrity_check"))) {
                throw new ValidationException("Файл копии повреждён");
            }
            // our schema has no triggers or views; a file that has them was not made by this program
            if (number(st, "SELECT COUNT(*) FROM sqlite_master WHERE type IN ('trigger', 'view')") > 0
                    || number(st, "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name IN "
                    + "('schema_version', 'account', 'user_profiles', 'soundboard_items')") != 4) {
                throw new ValidationException("Это не копия базы Voice Modulator");
            }
            if (number(st, "SELECT MAX(version) FROM schema_version") > SchemaInitializer.latestVersion()) {
                throw new ValidationException("Копия сделана в более новой версии программы");
            }
            if (number(st, "SELECT COUNT(*) FROM account") != 1) {
                throw new ValidationException("В копии нет аккаунта");
            }
        } catch (SQLException e) {
            throw new ValidationException("Это не копия базы Voice Modulator или файл повреждён");
        }
    }

    private static String text(Statement st, String sql) throws SQLException {
        try (ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    private static long number(Statement st, String sql) throws SQLException {
        try (ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getLong(1) : 0;
        }
    }

    private void rejectLiveDatabase(Path file) {
        boolean same;
        try {
            same = Files.exists(file) ? Files.isSameFile(file, database) : file.equals(database);
        } catch (IOException e) {
            same = file.equals(database);
        }
        if (same) {
            throw new ValidationException("Это рабочая база программы, выберите другой файл");
        }
    }

    private static void deleteQuietly(Path file) {
        if (file != null) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException e) {
                log.warn("Cannot delete temporary file {}", file);
            }
        }
    }
}