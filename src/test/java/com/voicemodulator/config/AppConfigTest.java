package com.voicemodulator.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppConfigTest {

    @Test
    void explicitPropertiesAreCopiedAndUserHomeIsExpanded() {
        Properties properties = new Properties();
        properties.setProperty(AppConfig.KEY_DATA_DIR, "${user.home}/voice-modulator-data");
        AppConfig config = AppConfig.of(properties);
        properties.setProperty(AppConfig.KEY_DATA_DIR, "changed-after-construction");

        assertEquals(Path.of(System.getProperty("user.home"), "voice-modulator-data"), config.dataDir());
    }

    @Test
    void unsetDatabaseUrlAndSeedUseDefaults() {
        AppConfig config = AppConfig.of(new Properties());

        assertEquals(Path.of(System.getProperty("user.home"), ".voice-modulator"), config.dataDir());
        assertEquals("jdbc:sqlite:" + config.dataDir().resolve("voicemod.db"), config.dbUrl());
        assertTrue(config.seedDefaultPresets());
    }

    @Test
    void blankCredentialsResolveToNull() {
        Properties properties = new Properties();
        properties.setProperty(AppConfig.KEY_DB_USER, "  ");
        properties.setProperty(AppConfig.KEY_DB_PASSWORD, "");
        AppConfig config = AppConfig.of(properties);

        assertNull(config.dbUser());
        assertNull(config.dbPassword());
    }

    @Test
    void booleanValuesAreTrimmedAndMissingValuesUseCallerDefault() {
        Properties properties = new Properties();
        properties.setProperty(AppConfig.KEY_DB_SEED, " false ");
        AppConfig config = AppConfig.of(properties);

        assertFalse(config.seedDefaultPresets());
        assertTrue(config.getBoolean("missing.setting", true));
        assertFalse(config.getBoolean("missing.setting", false));
    }

    @Test
    void loadOverlaysClasspathValuesWithSystemProperties() {
        String oldValue = System.getProperty(AppConfig.KEY_DB_URL);
        String override = "jdbc:sqlite:system-property-override.db";
        try {
            System.setProperty(AppConfig.KEY_DB_URL, override);

            assertEquals(override, AppConfig.load().dbUrl());
        } finally {
            if (oldValue == null) {
                System.clearProperty(AppConfig.KEY_DB_URL);
            } else {
                System.setProperty(AppConfig.KEY_DB_URL, oldValue);
            }
        }
    }

    @Test
    void getExpandsUserHomeInFallbackValues() {
        AppConfig config = AppConfig.of(new Properties());

        assertEquals(System.getProperty("user.home") + "/fallback", config.get("missing.key", "${user.home}/fallback"));
    }
}