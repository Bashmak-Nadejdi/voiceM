package com.voicemodulator.repository.db;

import com.voicemodulator.config.AppConfig;
import com.voicemodulator.exception.DatabaseException;
import com.voicemodulator.repository.TransactionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.function.Supplier;

/**
 * Hands out JDBC connections and manages transactions.
 * <p>
 * Outside a transaction every repository call opens a short-lived connection.
 * Inside {@link #inTransaction(Supplier)} the connection is bound to the current
 * thread, so all repository calls made by the callback share it and commit or
 * roll back together. Nested {@code inTransaction} calls join the outer one.
 */
public class ConnectionManager implements TransactionManager {

    private static final Logger log = LoggerFactory.getLogger(ConnectionManager.class);

    private final String url;
    private final DatabaseDialect dialect;
    private final Properties connectionProperties = new Properties();
    private final ThreadLocal<Connection> transactionConnection = new ThreadLocal<>();

    public ConnectionManager(AppConfig config) {
        this(config.dbUrl(), config.dbUser(), config.dbPassword());
    }

    public ConnectionManager(String url, String user, String password) {
        this.url = Objects.requireNonNull(url, "JDBC url");
        this.dialect = DatabaseDialect.fromUrl(url);
        if (user != null) {
            connectionProperties.setProperty("user", user);
        }
        if (password != null) {
            connectionProperties.setProperty("password", password);
        }
        if (dialect == DatabaseDialect.SQLITE) {
            // Read by sqlite-jdbc and applied as PRAGMAs on every new connection.
            connectionProperties.setProperty("foreign_keys", "true");
            connectionProperties.setProperty("busy_timeout", "5000");
            ensureSqliteDirectoryExists();
        }
        log.info("Database configured: {} ({})", url, dialect);
    }

    public DatabaseDialect dialect() {
        return dialect;
    }

    public String url() {
        return url;
    }

    /** Opens a new physical connection. The caller must close it. */
    public Connection openConnection() {
        try {
            return DriverManager.getConnection(url, connectionProperties);
        } catch (SQLException e) {
            throw new DatabaseException("Cannot open database connection to " + url, e);
        }
    }

    /** True if the current thread is inside {@link #inTransaction}. */
    public boolean isInTransaction() {
        return transactionConnection.get() != null;
    }

    /**
     * Runs {@code work} with a connection: the current transaction's connection
     * if there is one, otherwise a fresh auto-commit connection closed afterwards.
     */
    public <R> R withConnection(SqlFunction<Connection, R> work) {
        Connection tx = transactionConnection.get();
        try {
            if (tx != null) {
                return work.apply(tx);
            }
            try (Connection c = openConnection()) {
                return work.apply(c);
            }
        } catch (SQLException e) {
            throw SqlErrorTranslator.translate("Database operation failed", e);
        }
    }

    /**
     * Runs {@code work} in a transaction. Commits on normal return, rolls back
     * on any exception (which is re-thrown). Joins an existing transaction.
     */
    @Override
    public <R> R inTransaction(Supplier<R> work) {
        if (isInTransaction()) {
            return work.get();
        }
        try (Connection c = openConnection()) {
            c.setAutoCommit(false);
            transactionConnection.set(c);
            try {
                R result = work.get();
                c.commit();
                return result;
            } catch (Throwable t) {
                rollbackQuietly(c, t);
                throw t;
            } finally {
                transactionConnection.remove();
            }
        } catch (SQLException e) {
            throw SqlErrorTranslator.translate("Transaction failed", e);
        }
    }


    private static void rollbackQuietly(Connection c, Throwable cause) {
        try {
            c.rollback();
        } catch (SQLException e) {
            cause.addSuppressed(e);
        }
    }

    /** The SQLite database file, or empty for an in-memory or URI-style database. */
    public Optional<Path> databaseFile() {
        String path = url.substring(DatabaseDialect.SQLITE.urlPrefix().length());
        if (path.isBlank() || path.startsWith(":memory:") || path.startsWith("file:")) {
            return Optional.empty();
        }
        int query = path.indexOf('?');
        if (query >= 0) {
            path = path.substring(0, query);
        }
        return Optional.of(Path.of(path).toAbsolutePath().normalize());
    }

    private void ensureSqliteDirectoryExists() {
        Path parent = databaseFile().map(Path::getParent).orElse(null);
        if (parent != null && !Files.isDirectory(parent)) {
            try {
                Files.createDirectories(parent);
                log.info("Created database directory {}", parent);
            } catch (IOException e) {
                throw new DatabaseException("Cannot create database directory " + parent, e);
            }
        }
    }
}
