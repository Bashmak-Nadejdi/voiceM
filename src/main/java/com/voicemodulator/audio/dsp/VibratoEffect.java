package com.voicemodulator.audio.dsp;

import java.util.Arrays;
import java.util.Locale;

/**
 * Pitch wobble from a delay line whose length is swept by a sine LFO.
 * Depth 1 sweeps the delay by 6 ms: a strong, seasick warble; small depths give a shaky, elderly voice.
 */
public final class VibratoEffect implements AudioEffect {

    private static final float MAX_SWEEP_MS = 6f;
    private static final float BASE_MS = 2f;

    private final double rate;
    private final float depth;
    private final float[] line;
    private final float baseSamples;
    private final float sweepSamples;
    private final double phaseStep;
    private int pos;
    private double phase;

    public VibratoEffect(double rateHz, double depth, float sampleRate) {
        this.rate = rateHz;
        this.depth = (float) Math.min(1.0, Math.max(0.0, depth));
        this.baseSamples = BASE_MS * sampleRate / 1000f;
        this.sweepSamples = this.depth * MAX_SWEEP_MS * sampleRate / 1000f;
        this.line = new float[(int) Math.ceil(baseSamples + sweepSamples) + 4];
        this.phaseStep = 2 * Math.PI * rateHz / sampleRate;
    }

    @Override
    public void process(float[] samples, int offset, int length) {
        int n = line.length;
        for (int i = offset, end = offset + length; i < end; i++) {
            line[pos] = samples[i];
            float lfo = 0.5f + 0.5f * (float) Math.sin(phase);
            phase += phaseStep;
            if (phase > 2 * Math.PI) {
                phase -= 2 * Math.PI;
            }
            samples[i] = DelayLines.read(line, pos, baseSamples + sweepSamples * lfo);
            if (++pos == n) {
                pos = 0;
            }
        }
    }

    @Override
    public void reset() {
        Arrays.fill(line, 0f);
        pos = 0;
        phase = 0;
    }

    @Override
    public String name() {
        return String.format(Locale.ROOT, "vibrato(%.1f Hz, %.2f)", rate, depth);
    }
}
