package com.voicemodulator.config;

import com.voicemodulator.exception.VoiceModException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Immutable application configuration.
 * <p>
 * Resolution order (later wins): {@code application.properties} on the classpath,
 * then JVM system properties with the same keys (e.g. {@code -Ddb.url=...}).
 * The {@code ${user.home}} placeholder is expanded in string values.
 */
public final class AppConfig {

    public static final String KEY_DB_URL = "db.url";
    public static final String KEY_DB_USER = "db.user";
    public static final String KEY_DB_PASSWORD = "db.password";
    public static final String KEY_DB_SEED = "db.seed-default-presets";
    public static final String KEY_DATA_DIR = "app.data-dir";

    private static final String DEFAULT_RESOURCE = "application.properties";

    private final Properties props;

    private AppConfig(Properties props) {
        this.props = props;
    }

    /** Loads the default classpath configuration overlaid with system properties. */
    public static AppConfig load() {
        return load(DEFAULT_RESOURCE);
    }

    public static AppConfig load(String resourceName) {
        Properties p = new Properties();
        try (InputStream in = AppConfig.class.getClassLoader().getResourceAsStream(resourceName)) {
            if (in != null) {
                p.load(in);
            }
        } catch (IOException e) {
            throw new VoiceModException("Cannot read configuration resource " + resourceName, e);
        }
        for (String key : p.stringPropertyNames()) {
            String override = System.getProperty(key);
            if (override != null) {
                p.setProperty(key, override);
            }
        }
        return new AppConfig(p);
    }

    /** Builds a config from explicit properties — handy for tests (e.g. in-memory DB). */
    public static AppConfig of(Properties properties) {
        Properties copy = new Properties();
        copy.putAll(properties);
        return new AppConfig(copy);
    }

    public String get(String key, String defaultValue) {
        String value = props.getProperty(key, defaultValue);
        return value == null ? null : value.replace("${user.home}", System.getProperty("user.home"));
    }

    public boolean getBoolean(String key, boolean defaultValue) {
        String value = props.getProperty(key);
        return value == null ? defaultValue : Boolean.parseBoolean(value.trim());
    }

    public Path dataDir() {
        return Path.of(get(KEY_DATA_DIR, "${user.home}/.voice-modulator"));
    }

    public String dbUrl() {
        return get(KEY_DB_URL, "jdbc:sqlite:" + dataDir().resolve("voicemod.db"));
    }

    /** {@code null} when unset or blank (SQLite needs no credentials). */
    public String dbUser() {
        return blankToNull(get(KEY_DB_USER, null));
    }

    /** {@code null} when unset or blank. */
    public String dbPassword() {
        return blankToNull(get(KEY_DB_PASSWORD, null));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    public boolean seedDefaultPresets() {
        return getBoolean(KEY_DB_SEED, true);
    }
}
