package com.voicemodulator.service;

import com.voicemodulator.exception.ValidationException;
import com.voicemodulator.model.AppSettings;
import com.voicemodulator.model.SoundboardItem;
import com.voicemodulator.model.VoicePreset;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Central place for input validation rules. Methods named {@code check*}
 * throw a {@link ValidationException} listing <em>all</em> violations;
 * methods named {@code *Violations} just return them.
 */
public final class InputValidator {

    public static final int MAX_PROFILE_NAME = 50;
    public static final int MAX_PRESET_NAME = 60;
    public static final int MAX_DESCRIPTION = 500;
    public static final int MAX_SOUND_NAME = 80;

    public static final Set<Float> SUPPORTED_SAMPLE_RATES = Set.of(8_000f, 16_000f, 22_050f, 32_000f, 44_100f, 48_000f);
    public static final int MIN_BUFFER_SIZE = 128;
    public static final int MAX_BUFFER_SIZE = 8192;

    private static final Pattern CONTROL_CHARS = Pattern.compile("\\p{Cntrl}");

    private InputValidator() {
    }

    /**
     * Validates a display name and returns it stripped of surrounding whitespace.
     *
     * @throws ValidationException if blank, too long or containing control characters
     */
    public static String requireName(String raw, String field, int maxLength) {
        String value = raw == null ? "" : raw.strip();
        List<String> errors = new ArrayList<>();
        if (value.isEmpty()) {
            errors.add(field + " must not be blank");
        }
        if (value.length() > maxLength) {
            errors.add(field + " must be at most " + maxLength + " characters");
        }
        if (CONTROL_CHARS.matcher(value).find()) {
            errors.add(field + " must not contain control characters");
        }
        throwIfAny(errors);
        return value;
    }

    public static void checkVolume(double volume, String field) {
        if (!inRange(volume, SoundboardItem.MIN_VOLUME, SoundboardItem.MAX_VOLUME)) {
            throw new ValidationException(field + " must be between 0.0 and 1.0 (was " + volume + ")");
        }
    }

    // ---- presets ----

    public static List<String> presetViolations(VoicePreset p) {
        List<String> errors = new ArrayList<>();
        String name = p.getName() == null ? "" : p.getName().strip();
        if (name.isEmpty()) {
            errors.add("Preset name must not be blank");
        } else if (name.length() > MAX_PRESET_NAME) {
            errors.add("Preset name must be at most " + MAX_PRESET_NAME + " characters");
        }
        if (p.getDescription() != null && p.getDescription().length() > MAX_DESCRIPTION) {
            errors.add("Description must be at most " + MAX_DESCRIPTION + " characters");
        }
        if (p.getCategory() == null) {
            errors.add("Category is required");
        }
        range(errors, "Pitch (semitones)", p.getPitchSemitones(), VoicePreset.MIN_PITCH, VoicePreset.MAX_PITCH);
        range(errors, "Gain (dB)", p.getGainDb(), VoicePreset.MIN_GAIN_DB, VoicePreset.MAX_GAIN_DB);
        range(errors, "Delay (ms)", p.getDelayMs(), 0, VoicePreset.MAX_DELAY_MS);
        range(errors, "Delay feedback", p.getDelayFeedback(), 0, VoicePreset.MAX_DELAY_FEEDBACK);
        range(errors, "Delay mix", p.getDelayMix(), 0, 1);
        range(errors, "Reverb mix", p.getReverbMix(), 0, 1);
        range(errors, "Distortion", p.getDistortion(), 0, 1);
        range(errors, "Low cut (Hz)", p.getLowCutHz(), 0, VoicePreset.MAX_LOW_CUT_HZ);
        range(errors, "High cut (Hz)", p.getHighCutHz(), 0, VoicePreset.MAX_HIGH_CUT_HZ);
        if (p.getLowCutHz() > 0 && p.getHighCutHz() > 0 && p.getLowCutHz() >= p.getHighCutHz()) {
            errors.add("Low cut must be below high cut");
        }
        range(errors, "Ring modulation (Hz)", p.getRingModHz(), 0, VoicePreset.MAX_RING_MOD_HZ);
        range(errors, "Ring modulation mix", p.getRingModMix(), 0, 1);
        range(errors, "Tremolo rate (Hz)", p.getTremoloHz(), 0, VoicePreset.MAX_TREMOLO_HZ);
        range(errors, "Tremolo depth", p.getTremoloDepth(), 0, 1);
        range(errors, "Vibrato rate (Hz)", p.getVibratoHz(), 0, VoicePreset.MAX_VIBRATO_HZ);
        range(errors, "Vibrato depth", p.getVibratoDepth(), 0, 1);
        range(errors, "Chorus mix", p.getChorusMix(), 0, 1);
        range(errors, "Bitcrush", p.getBitcrush(), 0, 1);
        range(errors, "Formant (semitones)", p.getFormantSemitones(), VoicePreset.MIN_FORMANT, VoicePreset.MAX_FORMANT);
        range(errors, "Whisper", p.getWhisper(), 0, 1);
        range(errors, "Robot", p.getRobot(), 0, 1);
        range(errors, "Pitch jumps (semitones)", p.getPitchJump(), 0, VoicePreset.MAX_PITCH_JUMP);
        range(errors, "Stutter", p.getStutter(), 0, 1);
        range(errors, "Harmony voice 1 (semitones)", p.getHarmony1Semitones(), VoicePreset.MIN_HARMONY, VoicePreset.MAX_HARMONY);
        range(errors, "Harmony voice 2 (semitones)", p.getHarmony2Semitones(), VoicePreset.MIN_HARMONY, VoicePreset.MAX_HARMONY);
        range(errors, "Harmony mix", p.getHarmonyMix(), 0, 1);
        range(errors, "Flanger rate (Hz)", p.getFlangerHz(), 0, VoicePreset.MAX_FLANGER_HZ);
        range(errors, "Flanger mix", p.getFlangerMix(), 0, 1);
        range(errors, "Dropout", p.getDropout(), 0, 1);
        range(errors, "Hiss", p.getHiss(), 0, 1);
        return errors;
    }

    public static void checkPreset(VoicePreset p) {
        throwIfAny(presetViolations(p));
    }

    // ---- settings ----

    public static List<String> settingsViolations(AppSettings s) {
        List<String> errors = new ArrayList<>();
        if (s.getProfileId() == null) {
            errors.add("Settings must belong to a profile");
        }
        range(errors, "Master volume", s.getMasterVolume(), 0, 1);
        range(errors, "Soundboard volume", s.getSoundboardVolume(), 0, 1);
        if (!SUPPORTED_SAMPLE_RATES.contains(s.getSampleRate())) {
            errors.add("Sample rate must be one of " + SUPPORTED_SAMPLE_RATES + " (was " + s.getSampleRate() + ")");
        }
        int buf = s.getBufferSize();
        if (buf < MIN_BUFFER_SIZE || buf > MAX_BUFFER_SIZE || Integer.bitCount(buf) != 1) {
            errors.add("Buffer size must be a power of two between " + MIN_BUFFER_SIZE + " and " + MAX_BUFFER_SIZE
                    + " (was " + buf + ")");
        }
        return errors;
    }

    public static void checkSettings(AppSettings s) {
        throwIfAny(settingsViolations(s));
    }

    // ---- helpers ----

    private static void range(List<String> errors, String field, double value, double min, double max) {
        if (!inRange(value, min, max)) {
            errors.add(field + " must be between " + fmt(min) + " and " + fmt(max) + " (was " + fmt(value) + ")");
        }
    }

    private static boolean inRange(double v, double min, double max) {
        return !Double.isNaN(v) && v >= min && v <= max;
    }

    private static String fmt(double v) {
        return v == Math.rint(v) && !Double.isInfinite(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private static void throwIfAny(List<String> errors) {
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
    }
}
