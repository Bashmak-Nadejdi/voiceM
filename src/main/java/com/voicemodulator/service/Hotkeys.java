package com.voicemodulator.service;

import com.voicemodulator.exception.ValidationException;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Parses and normalizes hotkey strings into a canonical form so that
 * "ctrl + shift + 1", "Shift+Control+1" and "CTRL+SHIFT+1" are all the same key.
 * <p>
 * Canonical form: modifiers in the fixed order CTRL, ALT, SHIFT, META, then
 * exactly one key, joined by '+'. Examples: {@code F5}, {@code CTRL+ALT+K}, {@code SHIFT+NUMPAD3}.
 */
public final class Hotkeys {

    /** Declaration order defines the canonical order. */
    private enum Modifier { CTRL, ALT, SHIFT, META }

    private static final Map<String, String> ALIASES = Map.ofEntries(
            Map.entry("CONTROL", "CTRL"),
            Map.entry("OPTION", "ALT"),
            Map.entry("CMD", "META"),
            Map.entry("COMMAND", "META"),
            Map.entry("WIN", "META"),
            Map.entry("WINDOWS", "META"),
            Map.entry("SUPER", "META"),
            Map.entry("ESC", "ESCAPE"),
            Map.entry("RETURN", "ENTER"),
            Map.entry("DEL", "DELETE"),
            Map.entry("INS", "INSERT"),
            Map.entry("PGUP", "PAGE_UP"),
            Map.entry("PGDN", "PAGE_DOWN"));

    private static final Set<String> NAMED_KEYS = Set.of(
            "SPACE", "ENTER", "TAB", "ESCAPE", "BACKSPACE", "INSERT", "DELETE", "HOME", "END",
            "PAGE_UP", "PAGE_DOWN", "UP", "DOWN", "LEFT", "RIGHT", "MINUS", "EQUALS", "COMMA",
            "PERIOD", "SLASH", "BACKSLASH", "SEMICOLON", "QUOTE", "BACK_QUOTE", "OPEN_BRACKET",
            "CLOSE_BRACKET", "PAUSE", "PRINTSCREEN", "SCROLL_LOCK", "CAPS_LOCK", "NUM_LOCK");

    private static final Pattern SIMPLE_KEY = Pattern.compile("[A-Z0-9]|F([1-9]|1[0-9]|2[0-4])|NUMPAD[0-9]");

    private Hotkeys() {
    }

    /**
     * @return the canonical hotkey, or {@code null} if {@code raw} is null/blank (= "no hotkey")
     * @throws ValidationException if the combination is malformed
     */
    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        EnumSet<Modifier> modifiers = EnumSet.noneOf(Modifier.class);
        String key = null;
        for (String part : raw.toUpperCase(Locale.ROOT).split("\\+", -1)) {
            String token = part.strip().replaceAll("\\s+", "_");
            if (token.isEmpty()) {
                throw invalid(raw, "empty key in combination");
            }
            token = ALIASES.getOrDefault(token, token);
            Modifier modifier = asModifier(token);
            if (modifier != null) {
                modifiers.add(modifier);
            } else {
                if (key != null) {
                    throw invalid(raw, "only one non-modifier key is allowed");
                }
                if (!isValidKey(token)) {
                    throw invalid(raw, "unknown key '" + token + "'");
                }
                key = token;
            }
        }
        if (key == null) {
            throw invalid(raw, "a non-modifier key is required");
        }
        StringBuilder sb = new StringBuilder();
        for (Modifier m : modifiers) { // EnumSet iterates in declaration order
            sb.append(m.name()).append('+');
        }
        return sb.append(key).toString();
    }

    /** True if both strings denote the same hotkey (null/blank never matches). */
    public static boolean same(String a, String b) {
        String na = normalize(a);
        return na != null && na.equals(normalize(b));
    }

    private static Modifier asModifier(String token) {
        for (Modifier m : Modifier.values()) {
            if (m.name().equals(token)) {
                return m;
            }
        }
        return null;
    }

    private static boolean isValidKey(String token) {
        return SIMPLE_KEY.matcher(token).matches() || NAMED_KEYS.contains(token);
    }

    private static ValidationException invalid(String raw, String reason) {
        return new ValidationException("Invalid hotkey '" + raw + "': " + reason);
    }
}
