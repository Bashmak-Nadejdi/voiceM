package com.voicemodulator.audio.dsp;

import java.util.Arrays;
import java.util.Locale;

/**
 * Compact Schroeder/Freeverb-style reverb: four parallel damped comb filters
 * followed by two series all-pass filters. Delay lengths are the Freeverb
 * tunings scaled to the sample rate.
 */
public final class ReverbEffect implements AudioEffect {

    private static final int[] COMB_TUNING = {1116, 1188, 1277, 1356};
    private static final int[] ALLPASS_TUNING = {556, 441};
    private static final float COMB_FEEDBACK = 0.84f;
    private static final float DAMPING = 0.2f;
    private static final float ALLPASS_FEEDBACK = 0.5f;
    private static final float INPUT_GAIN = 0.05f;

    private final float mix;
    private final Comb[] combs = new Comb[COMB_TUNING.length];
    private final AllPass[] allPasses = new AllPass[ALLPASS_TUNING.length];

    /** @param mix 0 (dry) .. 1 (wet only) */
    public ReverbEffect(double mix, float sampleRate) {
        this.mix = (float) Math.min(1.0, Math.max(0.0, mix));
        double scale = sampleRate / 44_100.0;
        for (int i = 0; i < combs.length; i++) {
            combs[i] = new Comb(Math.max(1, (int) (COMB_TUNING[i] * scale)));
        }
        for (int i = 0; i < allPasses.length; i++) {
            allPasses[i] = new AllPass(Math.max(1, (int) (ALLPASS_TUNING[i] * scale)));
        }
    }

    @Override
    public void process(float[] samples, int offset, int length) {
        for (int i = offset, end = offset + length; i < end; i++) {
            float dry = samples[i];
            float input = dry * INPUT_GAIN;
            float wet = 0f;
            for (Comb c : combs) {
                wet += c.process(input);
            }
            for (AllPass a : allPasses) {
                wet = a.process(wet);
            }
            samples[i] = dry * (1f - mix) + wet * mix;
        }
    }

    @Override
    public void reset() {
        for (Comb c : combs) {
            c.clear();
        }
        for (AllPass a : allPasses) {
            a.clear();
        }
    }

    @Override
    public String name() {
        return String.format(Locale.ROOT, "reverb(mix %.2f)", mix);
    }

    private static final class Comb {
        private final float[] buf;
        private int idx;
        private float filterStore;

        Comb(int size) {
            buf = new float[size];
        }

        float process(float input) {
            float out = buf[idx];
            filterStore = out * (1f - DAMPING) + filterStore * DAMPING;
            buf[idx] = input + filterStore * COMB_FEEDBACK;
            if (++idx == buf.length) {
                idx = 0;
            }
            return out;
        }

        void clear() {
            Arrays.fill(buf, 0f);
            filterStore = 0f;
            idx = 0;
        }
    }

    private static final class AllPass {
        private final float[] buf;
        private int idx;

        AllPass(int size) {
            buf = new float[size];
        }

        float process(float input) {
            float buffered = buf[idx];
            float out = buffered - input;
            buf[idx] = input + buffered * ALLPASS_FEEDBACK;
            if (++idx == buf.length) {
                idx = 0;
            }
            return out;
        }

        void clear() {
            Arrays.fill(buf, 0f);
            idx = 0;
        }
    }
}
