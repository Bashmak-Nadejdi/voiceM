package com.voicemodulator.repository;

import com.voicemodulator.model.VoiceCategory;

/**
 * Filter for {@link VoicePresetRepository#search}. All fields are optional;
 * {@code null}/false means "no restriction".
 *
 * @param profileId     restricts results to presets visible to this profile
 *                      (built-ins + its own custom presets); required for {@code favoritesOnly}
 * @param text          case-insensitive substring of name or description
 * @param category      exact category
 * @param favoritesOnly only presets the profile marked as favorite
 * @param customOnly    only custom (non built-in) presets
 */
public record PresetSearchCriteria(Long profileId, String text, VoiceCategory category,
                                   boolean favoritesOnly, boolean customOnly) {

    public static PresetSearchCriteria forProfile(long profileId) {
        return new PresetSearchCriteria(profileId, null, null, false, false);
    }

    public PresetSearchCriteria withText(String value) {
        return new PresetSearchCriteria(profileId, value, category, favoritesOnly, customOnly);
    }

    public PresetSearchCriteria withCategory(VoiceCategory value) {
        return new PresetSearchCriteria(profileId, text, value, favoritesOnly, customOnly);
    }

    public PresetSearchCriteria favoritesOnly(boolean value) {
        return new PresetSearchCriteria(profileId, text, category, value, customOnly);
    }

    public PresetSearchCriteria customOnly(boolean value) {
        return new PresetSearchCriteria(profileId, text, category, favoritesOnly, value);
    }
}
