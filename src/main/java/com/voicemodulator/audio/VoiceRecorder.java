package com.voicemodulator.audio;

import com.voicemodulator.exception.AudioException;

import java.util.function.BooleanSupplier;

/**
 * Records short mono clips from a microphone and plays clips from memory.
 * Used by the voice check ("how do I sound?"): record once, listen with any preset.
 */
public interface VoiceRecorder {

    /**
     * Records mono samples in [-1, 1] until {@code maxSamples} are captured or {@code stop} returns true.
     * Blocks the calling thread.
     *
     * @param inputDevice device name, or {@code null} for the system default
     * @param levels      receives the input peak of each block (output peak is 0); may be {@code null}
     * @return the captured samples (possibly shorter than {@code maxSamples})
     */
    float[] record(String inputDevice, float sampleRate, int maxSamples, AudioLevelListener levels,
                   BooleanSupplier stop);

    /**
     * Plays mono samples asynchronously.
     *
     * @param outputDevice device name, or {@code null} for the system default
     */
    PlaybackHandle play(float[] samples, float sampleRate, double volume, String outputDevice);

    /** For wiring without audio hardware: every call fails with an {@link AudioException}. */
    static VoiceRecorder unsupported() {
        return new VoiceRecorder() {
            @Override
            public float[] record(String inputDevice, float sampleRate, int maxSamples, AudioLevelListener levels,
                                  BooleanSupplier stop) {
                throw new AudioException("Voice recording is not available");
            }

            @Override
            public PlaybackHandle play(float[] samples, float sampleRate, double volume, String outputDevice) {
                throw new AudioException("Clip playback is not available");
            }
        };
    }
}
