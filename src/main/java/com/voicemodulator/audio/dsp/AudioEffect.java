package com.voicemodulator.audio.dsp;

/**
 * A real-time DSP stage operating in place on mono float samples in [-1, 1].
 * <p>
 * Implementations are created for a fixed sample rate, keep their own state
 * (delay lines, filters) between calls, and are called from a single audio
 * thread — they need not be thread-safe, but must not allocate or block in
 * {@link #process}.
 * <p>
 * This is the extension hook for new effects: implement it and register a
 * provider in {@link PresetEffectMapper}.
 */
public interface AudioEffect {

    /** Processes {@code length} samples starting at {@code offset}, in place. */
    void process(float[] samples, int offset, int length);

    /** Clears internal state (e.g. delay tails). */
    default void reset() {
    }

    String name();
}
