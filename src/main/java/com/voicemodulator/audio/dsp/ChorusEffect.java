package com.voicemodulator.audio.dsp;

import java.util.Arrays;
import java.util.Locale;

/**
 * Three slightly detuned, delayed copies of the voice mixed with the original:
 * sounds like several voices at once (choir, crowd, "double" voice).
 */
public final class ChorusEffect implements AudioEffect {

    private static final float[] RATES_HZ = {0.61f, 0.87f, 1.29f};
    private static final float[] BASE_MS = {14f, 19f, 25f};
    private static final float SWEEP_MS = 3.5f;

    private final float mix;
    private final float[] line;
    private final float[] base = new float[3];
    private final float sweep;
    private final double[] phase = {0.0, 2.1, 4.2};
    private final double[] step = new double[3];
    private int pos;

    public ChorusEffect(double mix, float sampleRate) {
        this.mix = (float) Math.min(1.0, Math.max(0.0, mix));
        this.sweep = SWEEP_MS * sampleRate / 1000f;
        for (int v = 0; v < 3; v++) {
            base[v] = BASE_MS[v] * sampleRate / 1000f;
            step[v] = 2 * Math.PI * RATES_HZ[v] / sampleRate;
        }
        this.line = new float[(int) Math.ceil(base[2] + sweep) + 4];
    }

    @Override
    public void process(float[] samples, int offset, int length) {
        int n = line.length;
        for (int i = offset, end = offset + length; i < end; i++) {
            float dry = samples[i];
            line[pos] = dry;
            float wet = 0f;
            for (int v = 0; v < 3; v++) {
                float lfo = 0.5f + 0.5f * (float) Math.sin(phase[v]);
                phase[v] += step[v];
                if (phase[v] > 2 * Math.PI) {
                    phase[v] -= 2 * Math.PI;
                }
                wet += DelayLines.read(line, pos, base[v] + sweep * lfo);
            }
            wet /= 3f;
            samples[i] = dry * (1f - 0.5f * mix) + wet * mix;
            if (++pos == n) {
                pos = 0;
            }
        }
    }

    @Override
    public void reset() {
        Arrays.fill(line, 0f);
        pos = 0;
    }

    @Override
    public String name() {
        return String.format(Locale.ROOT, "chorus(mix %.2f)", mix);
    }
}
