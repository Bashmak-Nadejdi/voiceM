package com.voicemodulator.service;

import com.voicemodulator.exception.DuplicateEntityException;
import com.voicemodulator.exception.EntityNotFoundException;
import com.voicemodulator.exception.OperationNotAllowedException;
import com.voicemodulator.model.AppSettings;
import com.voicemodulator.model.SoundboardItem;
import com.voicemodulator.model.UserProfile;
import com.voicemodulator.repository.AppSettingsRepository;
import com.voicemodulator.repository.SoundboardRepository;
import com.voicemodulator.repository.TransactionManager;
import com.voicemodulator.repository.UserProfileRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Optional;

/**
 * Profiles and their settings.
 * <p>
 * Invariants maintained here:
 * <ul>
 *   <li>profile names are unique, case-insensitively (any alphabet);</li>
 *   <li>every profile has a settings row;</li>
 *   <li>once {@link #ensureActiveProfile()} has run, exactly one profile is active
 *       and the last profile can never be deleted;</li>
 *   <li>the push-to-talk hotkey never collides with a soundboard hotkey.</li>
 * </ul>
 */
public class ProfileService {

    private static final Logger log = LoggerFactory.getLogger(ProfileService.class);

    public static final String DEFAULT_PROFILE_NAME = "Default";

    private final UserProfileRepository profiles;
    private final AppSettingsRepository settings;
    private final SoundboardRepository soundboard;
    private final TransactionManager tx;
    private final AppEvents events;

    public ProfileService(UserProfileRepository profiles, AppSettingsRepository settings,
                          SoundboardRepository soundboard, TransactionManager tx, AppEvents events) {
        this.profiles = profiles;
        this.settings = settings;
        this.soundboard = soundboard;
        this.tx = tx;
        this.events = events;
    }

    // ---- profiles ----

    /**
     * Startup bootstrap: returns the active profile, activating the first existing
     * one or creating {@value #DEFAULT_PROFILE_NAME} if the database is empty.
     */
    public UserProfile ensureActiveProfile() {
        Optional<UserProfile> active = profiles.findActive();
        if (active.isPresent()) {
            return active.get();
        }
        UserProfile result = tx.inTransaction(() -> {
            List<UserProfile> all = profiles.findAll();
            UserProfile p = all.isEmpty() ? insertProfile(DEFAULT_PROFILE_NAME) : all.get(0);
            profiles.activate(p.getId());
            p.setActive(true);
            return p;
        });
        log.info("Active profile: {}", result.getName());
        events.fireActiveProfileChanged(result);
        return result;
    }

    /** @throws EntityNotFoundException if no profile is active (call {@link #ensureActiveProfile()} at startup) */
    public UserProfile getActiveProfile() {
        return profiles.findActive().orElseThrow(() -> new EntityNotFoundException("UserProfile", "active"));
    }

    public UserProfile getProfile(long id) {
        return profiles.findById(id).orElseThrow(() -> new EntityNotFoundException("UserProfile", id));
    }

    public List<UserProfile> listProfiles() {
        return profiles.findAll();
    }

    /** Creates a profile with default settings. The new profile is not activated. */
    public UserProfile createProfile(String rawName) {
        String name = InputValidator.requireName(rawName, "Profile name", InputValidator.MAX_PROFILE_NAME);
        return tx.inTransaction(() -> {
            ensureNameFree(name, null);
            return insertProfile(name);
        });
    }

    public UserProfile renameProfile(long id, String rawName) {
        String name = InputValidator.requireName(rawName, "Profile name", InputValidator.MAX_PROFILE_NAME);
        return tx.inTransaction(() -> {
            UserProfile p = getProfile(id);
            ensureNameFree(name, id);
            p.setName(name);
            return profiles.save(p);
        });
    }

    /** Makes the profile active (no-op if it already is). */
    public UserProfile switchProfile(long id) {
        UserProfile p = getProfile(id);
        if (p.isActive()) {
            return p;
        }
        profiles.activate(id);
        p.setActive(true);
        log.info("Switched to profile {}", p.getName());
        events.fireActiveProfileChanged(p);
        return p;
    }

    /**
     * Deletes the profile with its settings, custom presets, favorites and soundboard.
     * If it was active, another profile becomes active.
     *
     * @throws OperationNotAllowedException when it is the only profile
     */
    public void deleteProfile(long id) {
        UserProfile newActive = tx.inTransaction(() -> {
            UserProfile p = getProfile(id);
            if (profiles.count() <= 1) {
                throw new OperationNotAllowedException("Cannot delete the last remaining profile");
            }
            UserProfile replacement = null;
            if (p.isActive()) {
                replacement = profiles.findAll().stream()
                        .filter(other -> other.getId() != id)
                        .findFirst()
                        .orElseThrow();
                profiles.activate(replacement.getId());
                replacement.setActive(true);
            }
            profiles.deleteById(id);
            return replacement;
        });
        log.info("Deleted profile {}", id);
        if (newActive != null) {
            events.fireActiveProfileChanged(newActive);
        }
    }

    // ---- settings ----

    /** Returns the profile's settings, creating defaults if the row is missing. */
    public AppSettings getSettings(long profileId) {
        getProfile(profileId);
        return settings.findByProfileId(profileId)
                .orElseGet(() -> settings.save(AppSettings.defaultsFor(profileId)));
    }

    public AppSettings getActiveSettings() {
        return getSettings(getActiveProfile().getId());
    }

    /**
     * Validates and stores settings. The push-to-talk hotkey is normalized.
     *
     * @throws com.voicemodulator.exception.ValidationException on invalid values
     * @throws DuplicateEntityException if the push-to-talk hotkey is bound to a soundboard sound
     */
    public AppSettings updateSettings(AppSettings s) {
        InputValidator.checkSettings(s);
        s.setPushToTalkHotkey(Hotkeys.normalize(s.getPushToTalkHotkey()));
        s.setInputDeviceName(blankToNull(s.getInputDeviceName()));
        s.setOutputDeviceName(blankToNull(s.getOutputDeviceName()));
        AppSettings saved = tx.inTransaction(() -> {
            getProfile(s.getProfileId());
            String ptt = s.getPushToTalkHotkey();
            if (ptt != null) {
                Optional<SoundboardItem> clash = soundboard.findByHotkey(s.getProfileId(), ptt);
                if (clash.isPresent()) {
                    throw new DuplicateEntityException("Hotkey " + ptt + " is already bound to sound '"
                            + clash.get().getName() + "'");
                }
            }
            return settings.save(s);
        });
        events.fireSettingsChanged(saved);
        return saved;
    }

    // ---- helpers ----

    private UserProfile insertProfile(String name) {
        UserProfile p = profiles.save(new UserProfile(name));
        settings.save(AppSettings.defaultsFor(p.getId()));
        log.info("Created profile '{}' (id={})", name, p.getId());
        return p;
    }

    /** Case-insensitive check done in Java: SQLite's NOCASE folds only ASCII letters. */
    private void ensureNameFree(String name, Long exceptId) {
        boolean taken = profiles.findAll().stream()
                .anyMatch(p -> p.getName().equalsIgnoreCase(name) && !p.getId().equals(exceptId));
        if (taken) {
            throw new DuplicateEntityException("A profile named '" + name + "' already exists");
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
