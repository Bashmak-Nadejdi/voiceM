package com.voicemodulator.security;

import com.voicemodulator.config.AppConfig;
import com.voicemodulator.exception.AuthenticationException;
import com.voicemodulator.exception.OperationNotAllowedException;
import com.voicemodulator.exception.ValidationException;
import com.voicemodulator.model.AppSettings;
import com.voicemodulator.model.SoundboardItem;
import com.voicemodulator.model.UserProfile;
import com.voicemodulator.repository.Database;
import com.voicemodulator.repository.db.ConnectionManager;
import com.voicemodulator.repository.db.JdbcHelper;
import com.voicemodulator.testutil.TestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthServiceTest {

    private static final String PASSWORD = "correct1horse";

    @TempDir
    Path dir;

    private AppConfig config;
    private Instant now = Instant.parse("2026-01-01T10:00:00Z");
    private AuthService auth;

    @BeforeEach
    void open() {
        config = TestSupport.config(dir);
        Database.open(config); // schema
        auth = newService();
    }

    /** A new instance on the same file stands for a restart of the program. Few iterations keep the test fast. */
    private AuthService newService() {
        Clock clock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now;
            }
        };
        return new AuthService(new ConnectionManager(config), clock, 1_000);
    }

    private static char[] chars(String s) {
        return s.toCharArray();
    }

    private Session create() {
        return auth.createAccount("anna", chars(PASSWORD), chars(PASSWORD));
    }

    private void failLogin() {
        assertThrows(AuthenticationException.class, () -> auth.login("anna", chars("wrong1pass")));
    }

    @Test
    void createsAccountOnceAndLogsIn() {
        assertFalse(auth.hasAccount());
        create().close();
        assertTrue(auth.hasAccount());
        assertThrows(OperationNotAllowedException.class, this::create);
        assertEquals("anna", auth.login(" Anna ", chars(PASSWORD)).username());
        assertThrows(AuthenticationException.class, () -> auth.login("boris", chars(PASSWORD)));
    }

    @Test
    void validatesNewCredentials() {
        assertThrows(ValidationException.class, () -> auth.createAccount("a", chars(PASSWORD), chars(PASSWORD)));
        assertThrows(ValidationException.class, () -> auth.createAccount("anna", chars("short1"), chars("short1")));
        assertThrows(ValidationException.class,
                () -> auth.createAccount("anna", chars("lettersonly"), chars("lettersonly")));
        assertThrows(ValidationException.class, () -> auth.createAccount("anna", chars(PASSWORD), chars("other1pass")));
        assertFalse(auth.hasAccount());
    }

    @Test
    void storesOnlySaltedHash() throws Exception {
        create();
        JdbcHelper jdbc = new JdbcHelper(auth.connections());
        assertEquals(1, jdbc.queryLong("SELECT COUNT(*) FROM account WHERE length(password_hash) = 32 "
                + "AND length(hash_salt) = 16 AND length(key_salt) = 16 AND hash_salt <> key_salt"));
        assertFalse(fileContains(PASSWORD));
    }

    @Test
    void locksAfterFiveFailuresEvenAcrossRestart() {
        create();
        for (int i = 0; i < 4; i++) {
            failLogin();
        }
        assertTrue(auth.lockRemaining().isZero());
        auth = newService();
        failLogin();
        assertEquals(AuthService.LOCK_TIME, auth.lockRemaining());

        auth = newService();
        assertThrows(AuthenticationException.class, () -> auth.login("anna", chars(PASSWORD)),
                "even the right password is refused while locked");

        now = now.plus(AuthService.LOCK_TIME).plusSeconds(1);
        assertTrue(auth.lockRemaining().isZero());
        failLogin(); // a new series starts, one mistake does not lock again
        assertTrue(auth.lockRemaining().isZero());
        auth.login("anna", chars(PASSWORD));
    }

    @Test
    void successfulLoginResetsTheCounter() {
        create();
        for (int round = 0; round < 2; round++) {
            for (int i = 0; i < 4; i++) {
                failLogin();
            }
            auth.login("anna", chars(PASSWORD));
        }
        assertEquals(Duration.ZERO, auth.lockRemaining());
    }

    @Test
    void encryptsExistingAndNewSensitiveValues() throws Exception {
        Database plain = Database.open(config);
        long profile = plain.profiles().save(new UserProfile("P")).getId();
        plain.soundboard().save(new SoundboardItem(profile, "Old", "C:\\secret-old.wav"));
        AppSettings s = new AppSettings();
        s.setProfileId(profile);
        s.setInputDeviceName("Secret Microphone");
        plain.settings().save(s);
        assertTrue(fileContains("secret-old"));

        create().close();
        assertFalse(fileContains("secret-old"), "old plain text must not stay in free pages");
        assertFalse(fileContains("Secret Microphone"));
        assertThrows(OperationNotAllowedException.class, () -> Database.open(config));

        try (Session session = auth.login("anna", chars(PASSWORD))) {
            Database db = Database.open(config, session.cipher());
            db.soundboard().save(new SoundboardItem(profile, "New", "C:\\secret-new.wav"));
            assertEquals("C:\\secret-old.wav", db.soundboard().findByProfile(profile).get(0).getFilePath());
            assertEquals("C:\\secret-new.wav", db.soundboard().findByProfile(profile).get(1).getFilePath());
            assertEquals("Secret Microphone", db.settings().findByProfileId(profile).orElseThrow().getInputDeviceName());
        }
        assertFalse(fileContains("secret-new"));
    }

    private boolean fileContains(String text) throws Exception {
        return Files.readString(dir.resolve("test.db"), StandardCharsets.ISO_8859_1).contains(text);
    }
}