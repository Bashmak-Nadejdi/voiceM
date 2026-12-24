package com.voicemodulator.repository;

import com.voicemodulator.config.AppConfig;
import com.voicemodulator.repository.db.ConnectionManager;
import com.voicemodulator.repository.db.JdbcHelper;
import com.voicemodulator.repository.db.SchemaInitializer;
import com.voicemodulator.repository.jdbc.JdbcAppSettingsRepository;
import com.voicemodulator.repository.jdbc.JdbcSoundboardRepository;
import com.voicemodulator.repository.jdbc.JdbcUserProfileRepository;
import com.voicemodulator.repository.jdbc.JdbcVoicePresetRepository;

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

    private Database(ConnectionManager connections) {
        this.connections = connections;
        JdbcHelper jdbc = new JdbcHelper(connections);
        this.profiles = new JdbcUserProfileRepository(jdbc);
        this.settings = new JdbcAppSettingsRepository(jdbc);
        this.presets = new JdbcVoicePresetRepository(jdbc);
        this.soundboard = new JdbcSoundboardRepository(jdbc);
    }

    /** Opens the configured database and runs schema migrations / seeding. */
    public static Database open(AppConfig config) {
        ConnectionManager cm = new ConnectionManager(config);
        new SchemaInitializer(cm, config.seedDefaultPresets()).initialize();
        return new Database(cm);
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
