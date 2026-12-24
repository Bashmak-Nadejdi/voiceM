package com.voicemodulator.service;

import com.voicemodulator.model.AppSettings;
import com.voicemodulator.model.UserProfile;
import com.voicemodulator.model.VoicePreset;

/**
 * Callbacks for state changes made through the services. The audio layer
 * uses them to react (swap effects, reopen devices); a future UI can use
 * them to refresh views. Events are fired after the change is committed.
 * All methods are optional.
 */
public interface AppEventListener {

    default void onActiveProfileChanged(UserProfile profile) {
    }

    default void onSettingsChanged(AppSettings settings) {
    }

    /**
     * @param preset the newly selected (or edited) preset, or {@code null} for "no effect"
     */
    default void onActivePresetChanged(long profileId, VoicePreset preset) {
    }
}
