package com.voicemodulator.audio.dsp;

import java.util.Locale;

/** Periodic volume wobble. */
public final class TremoloEffect implements AudioEffect {

    private final double rate;
    private final float depth;
    private final double phaseStep;
    private double phase;

    public TremoloEffect(double rateHz, double depth, float sampleRate) {
        this.rate = rateHz;
        this.depth = (float) Math.min(1.0, Math.max(0.0, depth));
        this.phaseStep = 2 * Math.PI * rateHz / sampleRate;
    }

    @Override
    public void process(float[] samples, int offset, int length) {
        for (int i = offset, end = offset + length; i < end; i++) {
            float lfo = 0.5f + 0.5f * (float) Math.sin(phase); // 0..1
            phase += phaseStep;
            if (phase > 2 * Math.PI) {
                phase -= 2 * Math.PI;
            }
            samples[i] *= 1f - depth * lfo;
        }
    }

    @Override
    public void reset() {
        phase = 0;
    }

    @Override
    public String name() {
        return String.format(Locale.ROOT, "tremolo(%.1f Hz, %.2f)", rate, depth);
    }
}
