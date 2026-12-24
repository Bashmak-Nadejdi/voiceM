package com.voicemodulator.audio.dsp;

import java.util.Arrays;
import java.util.Locale;

/**
 * A very short delay (0.5–6 ms) that slowly sweeps back and forth, fed back into itself:
 * the "jet plane" whoosh, or a shimmering alien voice at faster rates.
 */
public final class FlangerEffect implements AudioEffect {

    private static final float MIN_MS = 0.5f;
    private static final float MAX_MS = 6f;
    private static final float FEEDBACK = 0.6f;

    private final double rate;
    private final float mix;
    private final float minDelay;
    private final float sweep;
    private final double phaseStep;
    private final float[] line;
    private double phase;
    private float last;
    private int pos;

    public FlangerEffect(double rateHz, double mix, float sampleRate) {
        this.rate = rateHz;
        this.mix = (float) Math.min(1.0, Math.max(0.0, mix));
        this.minDelay = MIN_MS * sampleRate / 1000f;
        this.sweep = (MAX_MS - MIN_MS) * sampleRate / 1000f;
        this.phaseStep = 2 * Math.PI * rateHz / sampleRate;
        this.line = new float[(int) Math.ceil(minDelay + sweep) + 4];
    }

    @Override
    public void process(float[] samples, int offset, int length) {
        int n = line.length;
        float norm = 1f / (1f + mix);
        for (int i = offset, end = offset + length; i < end; i++) {
            float dry = samples[i];
            line[pos] = dry + FEEDBACK * last;
            float lfo = 0.5f - 0.5f * (float) Math.cos(phase);
            phase += phaseStep;
            if (phase > 2 * Math.PI) {
                phase -= 2 * Math.PI;
            }
            float wet = DelayLines.read(line, pos, minDelay + sweep * lfo);
            last = wet;
            samples[i] = (dry + wet * mix) * norm;
            if (++pos == n) {
                pos = 0;
            }
        }
    }

    @Override
    public void reset() {
        Arrays.fill(line, 0f);
        phase = 0;
        last = 0f;
        pos = 0;
    }

    @Override
    public String name() {
        return String.format(Locale.ROOT, "flanger(%.2f Hz, mix %.2f)", rate, mix);
    }
}
