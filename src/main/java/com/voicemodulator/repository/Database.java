package com.voicemodulator.repository;

import com.voicemodulator.config.AppConfig;
import com.voicemodulator.exception.OperationNotAllowedException;
import com.voicemodulator.repository.db.ConnectionManager;
import com.voicemodulator.repository.db.JdbcHelper;
import com.voicemodulator.repository.db.SchemaInitializer;
import com.voicemodulator.repository.jdbc.JdbcAppSettingsRepository;
import com.voicemodulator.repository.jdbc.JdbcSoundboardRepository;
import com.voicemodulator.repository.jdbc.JdbcUserProfileRepository;
import com.voicemodulator.repository.jdbc.JdbcVoicePresetRepository;
import com.voicemodulator.security.FieldCipher;

/**
 * Entry point of the persistence layer: opens the database, brings the schema
 * up to date and exposes the repositories. Services receive repositories from here.
 */
public final class Database {

    private final ConnectionManager connections;
    private final UserProfileRepository profiles;
    private final AppSettingsRepository settings;
    private final VoicePresetRepository presets;
    private final SoundboardRepository soundboard;

    private Database(ConnectionManager connections, FieldCipher cipher) {
        this.connections = connections;
        JdbcHelper jdbc = new JdbcHelper(connections);
        this.profiles = new JdbcUserProfileRepository(jdbc);
        this.settings = new JdbcAppSettingsRepository(jdbc, cipher);
        this.presets = new JdbcVoicePresetRepository(jdbc);
        this.soundboard = new JdbcSoundboardRepository(jdbc, cipher);
    }

    /**
     * Opens a database that has no account (tests, console smoke test): nothing is encrypted.
     *
     * @throws OperationNotAllowedException if the database is protected by an account
     */
    public static Database open(AppConfig config) {
        return open(config, FieldCipher.NONE);
    }

    /** Opens the configured database, runs schema migrations / seeding; sensitive columns go through {@code cipher}. */
    public static Database open(AppConfig config, FieldCipher cipher) {
        ConnectionManager cm = new ConnectionManager(config);
        new SchemaInitializer(cm, config.seedDefaultPresets()).initialize();
        boolean hasAccount = new JdbcHelper(cm).queryLong("SELECT COUNT(*) FROM account") > 0;
        if (hasAccount && cipher == FieldCipher.NONE) {
            throw new OperationNotAllowedException("База защищена аккаунтом: сначала войдите");
        }
        return new Database(cm, cipher);
    }

    public ConnectionManager connections() {
        return connections;
    }

    public UserProfileRepository profiles() {
        return profiles;
    }

    public AppSettingsRepository settings() {
        return settings;
    }

    public VoicePresetRepository presets() {
        return presets;
    }

    public SoundboardRepository soundboard() {
        return soundboard;
    }
}
