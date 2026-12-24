package com.voicemodulator.audio;

/**
 * Loudness helpers for quiet microphones.
 * <p>
 * Most microphones deliver speech peaking at only -20..-30 dBFS, so even at 100 % volume the
 * voice sounds far too quiet. {@link #normalize} boosts a whole recording to a fixed peak;
 * an {@code AutoGain} instance is a streaming automatic gain control for the live engine:
 * it follows the voice level, raises quiet speech towards the target (up to {@link #MAX_GAIN}),
 * never boosts silence/background noise, and a soft limiter keeps peaks from clipping.
 */
public final class AutoGain {

    /** Peak the voice is brought to. */
    public static final float TARGET_PEAK = 0.85f;
    /** Highest boost: +24 dB. */
    public static final float MAX_GAIN = 16f;
    /** Below this level (about -46 dBFS) the signal is treated as silence and the gain is held. */
    private static final float SILENCE = 0.005f;

    private final float attack;
    private final float release;
    private final float gainUp;
    private final float gainDown;
    private float envelope;
    private float gain = 4f;

    public AutoGain(float sampleRate) {
        attack = coef(0.005f, sampleRate);   // envelope rises in ~5 ms
        release = coef(0.400f, sampleRate);  // and falls in ~400 ms
        gainUp = coef(1.5f, sampleRate);     // gain grows slowly (no pumping)
        gainDown = coef(0.05f, sampleRate);  // and drops fast on loud sounds
    }

    private static float coef(float seconds, float sampleRate) {
        return (float) (1.0 - Math.exp(-1.0 / (seconds * sampleRate)));
    }

    /** Processes {@code count} samples in place. */
    public void process(float[] samples, int count) {
        for (int i = 0; i < count; i++) {
            float x = samples[i];
            float a = Math.abs(x);
            envelope += (a - envelope) * (a > envelope ? attack : release);
            if (envelope > SILENCE) {
                float wanted = Math.min(MAX_GAIN, TARGET_PEAK / envelope);
                gain += (wanted - gain) * (wanted < gain ? gainDown : gainUp);
            }
            samples[i] = softLimit(x * gain);
        }
    }

    public void reset() {
        envelope = 0f;
        gain = 4f;
    }

    /** Transparent below 0.8, smoothly saturates towards ±1 above it. */
    public static float softLimit(float x) {
        float a = Math.abs(x);
        if (a <= 0.8f) {
            return x;
        }
        float over = (a - 0.8f) / 0.2f;
        float y = 0.8f + 0.2f * (float) Math.tanh(over);
        return Math.copySign(y, x);
    }

    /**
     * Scales a whole recording so its peak reaches {@link #TARGET_PEAK} (boost limited to
     * {@link #MAX_GAIN}; never quieter than recorded). Returns a new array.
     */
    public static float[] normalize(float[] samples) {
        float peak = PcmConverter.peak(samples, samples.length);
        float[] out = samples.clone();
        if (peak < 1e-4f) {
            return out;
        }
        float g = Math.max(1f, Math.min(MAX_GAIN, TARGET_PEAK / peak));
        for (int i = 0; i < out.length; i++) {
            out[i] = softLimit(out[i] * g);
        }
        return out;
    }
}
