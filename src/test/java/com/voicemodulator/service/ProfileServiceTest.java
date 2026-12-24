package com.voicemodulator.service;

import com.voicemodulator.exception.DuplicateEntityException;
import com.voicemodulator.exception.EntityNotFoundException;
import com.voicemodulator.exception.OperationNotAllowedException;
import com.voicemodulator.exception.ValidationException;
import com.voicemodulator.model.AppSettings;
import com.voicemodulator.model.UserProfile;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProfileServiceTest extends ServiceTestBase {

    @Test
    void bootstrapCreatesActiveDefaultProfile() {
        UserProfile p = profiles.getActiveProfile();
        assertEquals(ProfileService.DEFAULT_PROFILE_NAME, p.getName());
        assertTrue(p.isActive());
        assertEquals(1, profiles.listProfiles().size());
        assertEquals(p.getId(), profiles.ensureActiveProfile().getId(), "ensureActiveProfile is idempotent");
    }

    @Test
    void createTrimsNameAndCreatesSettings() {
        UserProfile p = profiles.createProfile("  Стример  ");
        assertEquals("Стример", p.getName());
        assertFalse(p.isActive(), "new profiles are not activated");
        AppSettings s = profiles.getSettings(p.getId());
        assertEquals(AppSettings.DEFAULT_BUFFER_SIZE, s.getBufferSize());
    }

    @Test
    void namesAreValidatedAndUniqueInAnyAlphabet() {
        assertThrows(ValidationException.class, () -> profiles.createProfile(" "));
        assertThrows(ValidationException.class, () -> profiles.createProfile("x".repeat(51)));
        assertThrows(ValidationException.class, () -> profiles.createProfile("tab\there"));

        profiles.createProfile("Геймер");
        assertThrows(DuplicateEntityException.class, () -> profiles.createProfile("гЕЙМЕР"));
        assertThrows(DuplicateEntityException.class, () -> profiles.createProfile("default"));
    }

    @Test
    void renameKeepsOwnNameAvailable() {
        UserProfile p = profiles.createProfile("Work");
        assertEquals("WORK", profiles.renameProfile(p.getId(), "WORK").getName(), "case change of own name is allowed");
        assertThrows(DuplicateEntityException.class, () -> profiles.renameProfile(p.getId(), "Default"));
        assertThrows(EntityNotFoundException.class, () -> profiles.renameProfile(999, "X"));
    }

    @Test
    void switchProfileFiresEventOnce() {
        List<String> seen = new ArrayList<>();
        core.events().addListener(new AppEventListener() {
            @Override
            public void onActiveProfileChanged(UserProfile profile) {
                seen.add(profile.getName());
            }
        });
        UserProfile work = profiles.createProfile("Work");
        profiles.switchProfile(work.getId());
        profiles.switchProfile(work.getId()); // already active: no event
        assertEquals(List.of("Work"), seen);
        assertEquals(work.getId(), profiles.getActiveProfile().getId());
    }

    @Test
    void cannotDeleteLastProfile() {
        assertThrows(OperationNotAllowedException.class, () -> profiles.deleteProfile(defaultId));
    }

    @Test
    void deletingActiveProfileActivatesAnother() {
        UserProfile work = profiles.createProfile("Work");
        profiles.deleteProfile(defaultId);
        assertEquals(work.getId(), profiles.getActiveProfile().getId());
        assertEquals(1, profiles.listProfiles().size());
    }

    @Test
    void updateSettingsValidatesEverything() {
        AppSettings s = profiles.getSettings(defaultId);
        s.setMasterVolume(-0.1);
        s.setSoundboardVolume(2);
        s.setSampleRate(12_345f);
        s.setBufferSize(1000);
        ValidationException e = assertThrows(ValidationException.class, () -> profiles.updateSettings(s));
        assertEquals(4, e.getViolations().size(), e.getViolations().toString());
    }

    @Test
    void updateSettingsNormalizesAndPersists() {
        AppSettings s = profiles.getSettings(defaultId);
        s.setPushToTalkHotkey("alt + v");
        s.setInputDeviceName("   ");
        s.setOutputDeviceName(" CABLE Input ");
        s.setMasterVolume(0.7);
        profiles.updateSettings(s);

        AppSettings loaded = profiles.getSettings(defaultId);
        assertEquals("ALT+V", loaded.getPushToTalkHotkey());
        assertNull(loaded.getInputDeviceName(), "blank device = system default");
        assertEquals("CABLE Input", loaded.getOutputDeviceName());
        assertEquals(0.7, loaded.getMasterVolume());
    }

    @Test
    void pushToTalkCannotReuseSoundHotkey() {
        soundboard.addSound(defaultId, "Horn", wav("horn.wav").toString(), "F5", 1.0);
        AppSettings s = profiles.getSettings(defaultId);
        s.setPushToTalkHotkey("f5");
        assertThrows(DuplicateEntityException.class, () -> profiles.updateSettings(s));
    }
}
