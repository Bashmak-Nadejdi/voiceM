package com.voicemodulator.repository;

import com.voicemodulator.exception.DatabaseException;
import com.voicemodulator.exception.DuplicateEntityException;
import com.voicemodulator.exception.EntityNotFoundException;
import com.voicemodulator.model.AppSettings;
import com.voicemodulator.model.UserProfile;
import com.voicemodulator.testutil.TestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProfileAndSettingsRepositoryTest {

    @TempDir
    Path dir;

    private UserProfileRepository profiles;
    private AppSettingsRepository settings;
    private VoicePresetRepository presets;

    @BeforeEach
    void setUp() {
        Database db = TestSupport.openDatabase(dir);
        profiles = db.profiles();
        settings = db.settings();
        presets = db.presets();
    }

    @Test
    void insertFindUpdateDelete() {
        UserProfile p = profiles.save(new UserProfile("Alice"));
        assertNotNull(p.getId());
        assertNotNull(p.getCreatedAt());

        UserProfile loaded = profiles.findById(p.getId()).orElseThrow();
        assertEquals("Alice", loaded.getName());
        assertEquals(p.getCreatedAt(), loaded.getCreatedAt(), "timestamps round-trip at millisecond precision");

        loaded.setName("Alicia");
        profiles.save(loaded);
        assertEquals("Alicia", profiles.findById(p.getId()).orElseThrow().getName());

        assertTrue(profiles.deleteById(p.getId()));
        assertTrue(profiles.findById(p.getId()).isEmpty());
        assertFalse(profiles.deleteById(p.getId()));
    }

    @Test
    void updatingMissingProfileFails() {
        UserProfile ghost = new UserProfile("Ghost");
        ghost.setId(12345L);
        assertThrows(EntityNotFoundException.class, () -> profiles.save(ghost));
    }

    @Test
    void namesAreUniqueIgnoringAsciiCase() {
        profiles.save(new UserProfile("Alice"));
        assertThrows(DuplicateEntityException.class, () -> profiles.save(new UserProfile("ALICE")));
    }

    @Test
    void onlyOneProfileIsActive() {
        UserProfile a = profiles.save(new UserProfile("A"));
        UserProfile b = profiles.save(new UserProfile("B"));
        profiles.activate(a.getId());
        profiles.activate(b.getId());

        assertEquals(b.getId(), profiles.findActive().orElseThrow().getId());
        assertFalse(profiles.findById(a.getId()).orElseThrow().isActive());
    }

    @Test
    void activatingMissingProfileRollsBack() {
        UserProfile a = profiles.save(new UserProfile("A"));
        profiles.activate(a.getId());
        assertThrows(EntityNotFoundException.class, () -> profiles.activate(999));
        assertEquals(a.getId(), profiles.findActive().orElseThrow().getId(), "previous active profile kept");
    }

    @Test
    void activePresetIsClearedWhenPresetIsDeleted() {
        UserProfile a = profiles.save(new UserProfile("A"));
        var custom = presets.save(presets.findByName("Гелиевый робот", null).orElseThrow().copyAsCustom("Mine", a.getId()));
        profiles.updateActivePreset(a.getId(), custom.getId());
        assertEquals(custom.getId(), profiles.findById(a.getId()).orElseThrow().getActivePresetId());

        presets.deleteById(custom.getId());
        assertNull(profiles.findById(a.getId()).orElseThrow().getActivePresetId());
    }

    @Test
    void settingsUpsertAndCascadeDelete() {
        UserProfile a = profiles.save(new UserProfile("A"));
        assertTrue(settings.findByProfileId(a.getId()).isEmpty());

        AppSettings s = AppSettings.defaultsFor(a.getId());
        s.setInputDeviceName("Mic");
        s.setPushToTalkHotkey("F8");
        settings.save(s);
        s.setMasterVolume(0.25);
        s.setSampleRate(48_000f);
        settings.save(s);

        AppSettings loaded = settings.findByProfileId(a.getId()).orElseThrow();
        assertEquals("Mic", loaded.getInputDeviceName());
        assertEquals(0.25, loaded.getMasterVolume());
        assertEquals(48_000f, loaded.getSampleRate());
        assertEquals("F8", loaded.getPushToTalkHotkey());
        assertTrue(loaded.isVoiceChangerEnabled());

        profiles.deleteById(a.getId());
        assertTrue(settings.findByProfileId(a.getId()).isEmpty(), "settings cascade with the profile");
    }

    @Test
    void settingsCheckConstraintsApply() {
        UserProfile a = profiles.save(new UserProfile("A"));
        AppSettings s = AppSettings.defaultsFor(a.getId());
        s.setMasterVolume(1.5);
        assertThrows(DatabaseException.class, () -> settings.save(s));
    }
}
