package com.voicemodulator.service;

import com.voicemodulator.exception.ValidationException;
import com.voicemodulator.model.AppSettings;
import com.voicemodulator.model.VoiceCategory;
import com.voicemodulator.model.VoicePreset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ValidationAndHotkeysTest {

    @ParameterizedTest
    @CsvSource({
            "'ctrl+1',                 CTRL+1",
            "' shift + control + 1 ',  CTRL+SHIFT+1",
            "'Shift+Alt+Ctrl+Win+F12', CTRL+ALT+SHIFT+META+F12",
            "'ctrl+ctrl+a',            CTRL+A",
            "'esc',                    ESCAPE",
            "'cmd+page up',            META+PAGE_UP",
            "'numpad7',                NUMPAD7",
            "'option+del',             ALT+DELETE"
    })
    void normalizesHotkeys(String raw, String expected) {
        assertEquals(expected, Hotkeys.normalize(raw));
    }

    @ParameterizedTest
    @ValueSource(strings = {"CTRL", "CTRL+SHIFT", "A+B", "CTRL+", "+A", "CTRL++A", "F25", "HYPER+A", "ctrl+ä"})
    void rejectsInvalidHotkeys(String raw) {
        assertThrows(ValidationException.class, () -> Hotkeys.normalize(raw));
    }

    @Test
    void blankHotkeyMeansNone() {
        assertNull(Hotkeys.normalize(null));
        assertNull(Hotkeys.normalize("  "));
        assertTrue(Hotkeys.same("ctrl+1", "CONTROL + 1"));
        assertFalse(Hotkeys.same(null, null));
    }

    @Test
    void requireNameTrimsAndChecks() {
        assertEquals("Name", InputValidator.requireName("  Name ", "Field", 10));
        ValidationException e = assertThrows(ValidationException.class,
                () -> InputValidator.requireName("bad\nname that is too long", "Field", 10));
        assertEquals(2, e.getViolations().size());
        assertThrows(ValidationException.class, () -> InputValidator.requireName(null, "Field", 10));
    }

    @Test
    void presetLimitsAreInclusive() {
        VoicePreset edge = new VoicePreset("Edge", VoiceCategory.CUSTOM).withPitch(24).withGain(-30)
                .withDelay(2000, 0.95, 1).withReverb(1).withDistortion(0);
        assertTrue(InputValidator.presetViolations(edge).isEmpty());
        edge.setPitchSemitones(24.01);
        assertEquals(1, InputValidator.presetViolations(edge).size());
    }

    @Test
    void settingsBufferMustBePowerOfTwo() {
        AppSettings s = AppSettings.defaultsFor(1L);
        assertTrue(InputValidator.settingsViolations(s).isEmpty(), "defaults are valid");
        for (int ok : new int[]{128, 256, 2048, 8192}) {
            s.setBufferSize(ok);
            assertTrue(InputValidator.settingsViolations(s).isEmpty(), "buffer " + ok);
        }
        for (int bad : new int[]{64, 1000, 16384}) {
            s.setBufferSize(bad);
            assertEquals(1, InputValidator.settingsViolations(s).size(), "buffer " + bad);
        }
    }
}
