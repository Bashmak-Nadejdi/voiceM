package com.voicemodulator.model;

import java.util.Locale;

/**
 * High-level grouping used by the voice catalog for browsing and filtering.
 */
public enum VoiceCategory {
    BASIC("Basic"),
    HUMAN("Human"),
    ROBOTIC("Robotic"),
    CREATURE("Creature"),
    FUNNY("Funny"),
    AMBIENT("Ambient"),
    CUSTOM("Custom");

    private final String displayName;

    VoiceCategory(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    /**
     * Case-insensitive lookup that tolerates surrounding whitespace.
     *
     * @throws IllegalArgumentException if the value does not match any category
     */
    public static VoiceCategory fromString(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Voice category must not be blank");
        }
        return VoiceCategory.valueOf(value.trim().toUpperCase(Locale.ROOT));
    }
}
