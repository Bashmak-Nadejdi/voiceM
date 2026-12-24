package com.voicemodulator.security;

import com.voicemodulator.config.AppConfig;
import com.voicemodulator.exception.AuthenticationException;
import com.voicemodulator.exception.OperationNotAllowedException;
import com.voicemodulator.exception.ValidationException;
import com.voicemodulator.repository.db.ConnectionManager;
import com.voicemodulator.repository.db.JdbcHelper;
import com.voicemodulator.repository.db.SchemaInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.security.MessageDigest;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * The local account: creation on first run, login, and lockout.
 * <p>
 * The database holds a salted PBKDF2 hash of the password. The AES key for the encrypted columns is
 * derived from the same password with a different salt and exists only inside the {@link Session}.
 * The failure counter and the lock time are stored too, so restarting the program does not reset them.
 */
public final class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    public static final int MAX_ATTEMPTS = 5;
    public static final Duration LOCK_TIME = Duration.ofMinutes(5);
    public static final int MIN_PASSWORD = 8;
    public static final int MAX_PASSWORD = 128;
    public static final int MIN_USERNAME = 3;
    public static final int MAX_USERNAME = 30;

    private record Account(String username, byte[] hash, byte[] hashSalt, byte[] keySalt, int iterations,
                           int failedAttempts, Instant lockedUntil) {
    }

    private final ConnectionManager connections;
    private final JdbcHelper jdbc;
    private final Clock clock;
    private final int iterations;

    AuthService(ConnectionManager connections, Clock clock, int iterations) {
        this.connections = connections;
        this.jdbc = new JdbcHelper(connections);
        this.clock = clock;
        this.iterations = iterations;
    }

    /** Opens the configured database, upgrades its schema and returns the account service for it. */
    public static AuthService open(AppConfig config) {
        ConnectionManager cm = new ConnectionManager(config);
        new SchemaInitializer(cm, config.seedDefaultPresets()).initialize();
        return new AuthService(cm, Clock.systemUTC(), PasswordHasher.DEFAULT_ITERATIONS);
    }

    public ConnectionManager connections() {
        return connections;
    }

    public boolean hasAccount() {
        return jdbc.queryLong("SELECT COUNT(*) FROM account") > 0;
    }

    /**
     * Creates the only account of this database and logs in. Values that an older version of the
     * program stored in the open are encrypted in the same transaction.
     */
    public synchronized Session createAccount(String username, char[] password, char[] repeated) {
        String name = username == null ? "" : username.strip();
        checkNewCredentials(name, password, repeated);
        if (hasAccount()) {
            throw new OperationNotAllowedException("Аккаунт уже создан");
        }
        byte[] hashSalt = PasswordHasher.newSalt();
        byte[] keySalt = PasswordHasher.newSalt();
        byte[] hash = PasswordHasher.derive(password, hashSalt, iterations);
        AesGcmFieldCipher cipher = deriveCipher(password, keySalt, iterations);
        try {
            connections.runInTransaction(() -> {
                jdbc.update("INSERT INTO account (id, username, password_hash, hash_salt, key_salt, iterations, "
                        + "created_at) VALUES (1, ?, ?, ?, ?, ?, ?)",
                        name, hash, hashSalt, keySalt, iterations, Instant.now(clock));
                encryptExistingValues(cipher);
            });
            removeOldPlainText();
        } catch (RuntimeException e) {
            cipher.close();
            throw e;
        }
        log.info("Account created");
        return new Session(name, cipher);
    }

    /**
     * Checks the name and password.
     *
     * @throws AuthenticationException if they are wrong or the account is locked
     */
    public synchronized Session login(String username, char[] password) {
        Account a = findAccount().orElseThrow(() -> new AuthenticationException("Аккаунт ещё не создан"));
        Instant now = Instant.now(clock);
        if (a.lockedUntil() != null && now.isBefore(a.lockedUntil())) {
            throw new AuthenticationException(lockedMessage(Duration.between(now, a.lockedUntil())));
        }
        // the hash is computed even for a wrong name, so the answer takes the same time either way
        byte[] actual = PasswordHasher.derive(password, a.hashSalt(), a.iterations());
        boolean passwordOk = MessageDigest.isEqual(actual, a.hash());
        boolean nameOk = username != null && a.username().equalsIgnoreCase(username.strip());
        if (!passwordOk || !nameOk) {
            throw new AuthenticationException(registerFailure(a, now));
        }
        jdbc.update("UPDATE account SET failed_attempts = 0, locked_until = NULL WHERE id = 1");
        log.info("Login succeeded");
        return new Session(a.username(), deriveCipher(password, a.keySalt(), a.iterations()));
    }

    /** Time left until login is possible again; zero when the account is not locked. */
    public Duration lockRemaining() {
        Instant now = Instant.now(clock);
        return findAccount().map(Account::lockedUntil)
                .filter(now::isBefore)
                .map(until -> Duration.between(now, until))
                .orElse(Duration.ZERO);
    }

    private String registerFailure(Account a, Instant now) {
        // a lock that has already run out starts a new series of attempts
        int failures = (a.lockedUntil() != null ? 0 : a.failedAttempts()) + 1;
        Instant lock = failures >= MAX_ATTEMPTS ? now.plus(LOCK_TIME) : null;
        jdbc.update("UPDATE account SET failed_attempts = ?, locked_until = ? WHERE id = 1", failures, lock);
        log.warn("Login failed ({} of {})", failures, MAX_ATTEMPTS);
        return lock != null ? lockedMessage(LOCK_TIME)
                : "Неверное имя или пароль. Осталось попыток: " + (MAX_ATTEMPTS - failures);
    }

    public static String lockedMessage(Duration left) {
        long s = Math.max(1, left.plusMillis(999).toSeconds());
        return String.format("Вход заблокирован после %d ошибок. Повторите через %d:%02d", MAX_ATTEMPTS, s / 60, s % 60);
    }

    private static void checkNewCredentials(String name, char[] password, char[] repeated) {
        List<String> errors = new ArrayList<>();
        if (name.length() < MIN_USERNAME || name.length() > MAX_USERNAME) {
            errors.add("Имя: от " + MIN_USERNAME + " до " + MAX_USERNAME + " символов");
        } else if (!name.matches("[\\p{L}\\p{N}._-]+")) {
            errors.add("Имя: только буквы, цифры, точка, дефис и подчёркивание");
        }
        if (password.length < MIN_PASSWORD || password.length > MAX_PASSWORD) {
            errors.add("Пароль: от " + MIN_PASSWORD + " до " + MAX_PASSWORD + " символов");
        } else {
            boolean letter = false;
            boolean digit = false;
            for (char c : password) {
                letter |= Character.isLetter(c);
                digit |= Character.isDigit(c);
            }
            if (!letter || !digit) {
                errors.add("Пароль: нужна хотя бы одна буква и одна цифра");
            }
        }
        if (!Arrays.equals(password, repeated)) {
            errors.add("Пароли не совпадают");
        }
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
    }

    private static AesGcmFieldCipher deriveCipher(char[] password, byte[] keySalt, int iterations) {
        byte[] key = PasswordHasher.derive(password, keySalt, iterations);
        try {
            return new AesGcmFieldCipher(key);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    private Optional<Account> findAccount() {
        return jdbc.queryOne("SELECT username, password_hash, hash_salt, key_salt, iterations, failed_attempts, "
                        + "locked_until FROM account WHERE id = 1",
                rs -> new Account(rs.getString("username"), rs.getBytes("password_hash"), rs.getBytes("hash_salt"),
                        rs.getBytes("key_salt"), rs.getInt("iterations"), rs.getInt("failed_attempts"),
                        JdbcHelper.getInstant(rs, "locked_until")));
    }

    private void encryptExistingValues(FieldCipher cipher) {
        record Sound(long id, String path) {
        }
        record Devices(long profileId, String input, String output) {
        }
        for (Sound s : jdbc.query("SELECT id, file_path FROM soundboard_items",
                rs -> new Sound(rs.getLong("id"), rs.getString("file_path")))) {
            jdbc.update("UPDATE soundboard_items SET file_path = ? WHERE id = ?", cipher.encrypt(s.path()), s.id());
        }
        for (Devices d : jdbc.query("SELECT profile_id, input_device_name, output_device_name FROM app_settings",
                rs -> new Devices(rs.getLong("profile_id"), rs.getString("input_device_name"),
                        rs.getString("output_device_name")))) {
            jdbc.update("UPDATE app_settings SET input_device_name = ?, output_device_name = ? WHERE profile_id = ?",
                    cipher.encrypt(d.input()), cipher.encrypt(d.output()), d.profileId());
        }
    }

    /** Rewrites the file, because SQLite keeps old values in free pages after an UPDATE. */
    private void removeOldPlainText() {
        connections.withConnection(c -> {
            try (Statement st = c.createStatement()) {
                st.execute("VACUUM");
            }
            return null;
        });
    }
}