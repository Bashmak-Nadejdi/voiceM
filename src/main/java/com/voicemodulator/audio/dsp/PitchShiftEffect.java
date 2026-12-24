package com.voicemodulator.audio.dsp;

import java.util.Arrays;
import java.util.Locale;

/**
 * Real-time pitch shifter: a modulated delay line with two cross-fading read
 * taps and correlation-aligned splicing (a time-domain SOLA variant).
 * <p>
 * Each tap reads the circular buffer at {@code ratio} samples per input sample,
 * which resamples the signal up or down while keeping its duration. A tap lives
 * for one cycle and then restarts at the other end of the delay window; the two
 * taps are half a cycle apart and cross-faded with complementary sin² gains, so a
 * tap is silent when it restarts.
 * <p>
 * The naive version restarts a tap at a fixed offset, so the two taps are
 * generally out of phase and the cross-fade smears the pitch (several percent
 * off for pure tones). Here the restart position is chosen within a search
 * range to maximize the normalized cross-correlation with the tap that is
 * currently audible, so the taps are in phase and the pitch is accurate.
 * <p>
 * Latency is roughly window + correlation + search length (≈ 50 ms upward, less downward).
 */
public final class PitchShiftEffect implements AudioEffect {

    private static final double WINDOW_SECONDS = 0.030;
    /** Search range for the splice point: ≥ one period of the lowest expected voice pitch (~70 Hz). */
    private static final double SEARCH_SECONDS = 0.015;
    private static final double CORRELATION_SECONDS = 0.008;

    private final double semitones;
    private final double ratio;
    /** Change of each tap's delay per sample. */
    private final double drift;
    private final int window;
    private final int search;
    private final int corrLength;
    private final int minDelay;
    /** Lifetime of a tap in samples. */
    private final double cycle;

    private final float[] buffer;
    private final int mask;
    private int writePos;
    private final double[] delay = new double[2];
    private final double[] age = new double[2];

    public PitchShiftEffect(double semitones, float sampleRate) {
        this.semitones = semitones;
        this.ratio = Math.pow(2.0, semitones / 12.0);
        this.drift = 1.0 - ratio;
        this.window = Math.max(64, (int) (sampleRate * WINDOW_SECONDS));
        this.search = Math.max(16, (int) (sampleRate * SEARCH_SECONDS));
        this.corrLength = Math.max(16, (int) (sampleRate * CORRELATION_SECONDS));
        this.minDelay = corrLength + 4; // keeps forward correlation reads behind the write head
        this.cycle = window / Math.max(1e-6, Math.abs(drift));
        int needed = window + minDelay + search + corrLength + 8;
        int size = Integer.highestOneBit(needed) << 1;
        this.buffer = new float[size];
        this.mask = size - 1;
        reset();
    }

    @Override
    public void process(float[] samples, int offset, int length) {
        for (int i = offset, end = offset + length; i < end; i++) {
            buffer[writePos] = samples[i];
            double out = 0.0;
            for (int k = 0; k < 2; k++) {
                double g = Math.sin(Math.PI * age[k] / cycle);
                out += g * g * read(writePos - delay[k]);
                delay[k] += drift;
                age[k] += 1.0;
                if (age[k] >= cycle) {
                    age[k] -= cycle;
                    delay[k] = alignedBirthDelay(delay[1 - k]);
                }
            }
            samples[i] = (float) out;
            writePos = (writePos + 1) & mask;
        }
    }

    /** Delay at which a tap (re)starts: far end of the window when reading faster, near end when slower. */
    private double birthBase() {
        return ratio > 1.0 ? window + minDelay : minDelay;
    }

    /**
     * Picks the restart delay in [base, base + search] whose upcoming samples best
     * match (normalized cross-correlation) those of the currently audible tap.
     */
    private double alignedBirthDelay(double otherDelay) {
        int base = (int) birthBase();
        int ref = (int) Math.floor(writePos - otherDelay);
        double bestScore = Double.NEGATIVE_INFINITY;
        int bestK = 0;
        for (int k = 0; k <= search; k++) {
            int cand = writePos - (base + k);
            double xc = 0.0;
            double energy = 1e-9;
            for (int j = 0; j < corrLength; j++) {
                float c = buffer[(cand + j) & mask];
                xc += buffer[(ref + j) & mask] * c;
                energy += c * c;
            }
            double score = xc / Math.sqrt(energy);
            if (score > bestScore) {
                bestScore = score;
                bestK = k;
            }
        }
        return base + bestK;
    }

    /** Linear interpolation at a fractional buffer position (may be negative; wraps via mask). */
    private float read(double pos) {
        int i0 = (int) Math.floor(pos);
        float frac = (float) (pos - i0);
        float a = buffer[i0 & mask];
        float b = buffer[(i0 + 1) & mask];
        return a + (b - a) * frac;
    }

    @Override
    public void reset() {
        Arrays.fill(buffer, 0f);
        writePos = 0;
        age[0] = 0.0;
        age[1] = cycle / 2.0;
        delay[0] = birthBase();
        delay[1] = birthBase() + drift * (cycle / 2.0);
    }

    public double ratio() {
        return ratio;
    }

    @Override
    public String name() {
        return String.format(Locale.ROOT, "pitch(%+.1f st)", semitones);
    }
}
