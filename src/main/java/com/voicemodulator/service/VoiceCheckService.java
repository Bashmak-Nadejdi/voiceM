package com.voicemodulator.service;

import com.voicemodulator.audio.AudioLevelListener;
import com.voicemodulator.audio.PlaybackHandle;
import com.voicemodulator.audio.VoiceRecorder;
import com.voicemodulator.audio.dsp.EffectChain;
import com.voicemodulator.audio.dsp.PresetEffectMapper;
import com.voicemodulator.exception.OperationNotAllowedException;
import com.voicemodulator.exception.ValidationException;
import com.voicemodulator.model.AppSettings;
import com.voicemodulator.model.UserProfile;
import com.voicemodulator.model.VoicePreset;

import java.time.Duration;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * "How do I sound?": records a short phrase from the microphone, then plays it back
 * either as recorded or through the active preset. The same recording can be replayed
 * after switching presets, so voices can be compared on one phrase.
 * Playback goes to the system default device (speakers/headphones), not to the
 * configured output, which may be a virtual cable nobody listens to.
 */
public class VoiceCheckService {

    public static final Duration MAX_DURATION = Duration.ofSeconds(30);
    private static final int BLOCK = 1024;

    /** A recorded phrase: mono samples in [-1, 1]. */
    public record Recording(float[] samples, float sampleRate) {
        public Duration duration() {
            return Duration.ofMillis(Math.round(samples.length * 1000.0 / sampleRate));
        }
    }

    private final ProfileService profiles;
    private final VoiceCatalogService catalog;
    private final AudioService audio;
    private final VoiceRecorder recorder;
    private final PresetEffectMapper effectMapper;

    private volatile PlaybackHandle current;
    private volatile Recording last;

    public VoiceCheckService(ProfileService profiles, VoiceCatalogService catalog, AudioService audio,
                             VoiceRecorder recorder, PresetEffectMapper effectMapper) {
        this.profiles = profiles;
        this.catalog = catalog;
        this.audio = audio;
        this.recorder = recorder;
        this.effectMapper = effectMapper;
    }

    /**
     * Records from the active profile's microphone. Blocks until {@code duration} has passed
     * or {@code stop} returns true.
     *
     * @throws OperationNotAllowedException while the live voice changer is running (it holds the mic)
     */
    public Recording record(Duration duration, AudioLevelListener levels, BooleanSupplier stop) {
        if (duration.isNegative() || duration.isZero() || duration.compareTo(MAX_DURATION) > 0) {
            throw new ValidationException("Recording length must be between 0 and "
                    + MAX_DURATION.toSeconds() + " seconds (was " + duration + ")");
        }
        if (audio.isVoiceChangerRunning()) {
            throw new OperationNotAllowedException("Turn the voice changer off before the voice check");
        }
        stopPlayback();
        AppSettings s = profiles.getActiveSettings();
        int maxSamples = (int) Math.round(s.getSampleRate() * duration.toMillis() / 1000.0);
        float[] samples = recorder.record(s.getInputDeviceName(), s.getSampleRate(), maxSamples, levels,
                stop == null ? () -> false : stop);
        Recording r = new Recording(samples, s.getSampleRate());
        last = r;
        return r;
    }

    /** The most recent recording, e.g. to preview an unsaved preset in the editor. */
    public Optional<Recording> lastRecording() {
        return Optional.ofNullable(last);
    }

    /** Plays the recording through any preset, saved or not ({@code null} = clean). */
    public PlaybackHandle playWith(Recording recording, VoicePreset preset) {
        return play(process(recording, preset).samples(), recording.sampleRate());
    }

    /** Plays the recording through the active profile's current preset. */
    public PlaybackHandle playProcessed(Recording recording) {
        return play(process(recording, activePreset()).samples(), recording.sampleRate());
    }

    /** Plays the recording as captured. */
    public PlaybackHandle playOriginal(Recording recording) {
        return play(recording.samples(), recording.sampleRate());
    }

    /** Runs the recording through the preset's effect chain ({@code null} = unchanged copy). */
    public Recording process(Recording recording, VoicePreset preset) {
        float[] out = recording.samples().clone();
        EffectChain chain = effectMapper.buildChain(preset, recording.sampleRate());
        chain.reset();
        for (int off = 0; off < out.length; off += BLOCK) {
            chain.process(out, off, Math.min(BLOCK, out.length - off));
        }
        return new Recording(out, recording.sampleRate());
    }

    public void stopPlayback() {
        PlaybackHandle h = current;
        if (h != null) {
            h.stop();
            current = null;
        }
    }

    private PlaybackHandle play(float[] samples, float sampleRate) {
        stopPlayback();
        AppSettings s = profiles.getActiveSettings();
        PlaybackHandle h = recorder.play(samples, sampleRate, s.getMasterVolume(), null);
        current = h;
        return h;
    }

    private VoicePreset activePreset() {
        UserProfile p = profiles.getActiveProfile();
        return catalog.getActivePreset(p.getId()).orElse(null);
    }
}
