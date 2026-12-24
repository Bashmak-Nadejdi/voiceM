package com.voicemodulator.audio.dsp;

import java.util.Locale;

/**
 * Butterworth-style low-pass or high-pass filter (RBJ biquad, Q = 0.707), optionally cascaded
 * for a steeper slope. Two high/low-pass filters together give the band-limited sound of a
 * telephone, radio or walkie-talkie; a low-pass alone sounds muffled ("through a wall", underwater).
 */
public final class BiquadFilterEffect implements AudioEffect {

    public enum Type { LOW_PASS, HIGH_PASS }

    private final Type type;
    private final double cutoffHz;
    private final int stages;
    private final float b0, b1, b2, a1, a2;
    private final float[] x1, x2, y1, y2;

    /** @param stages number of cascaded biquads (12 dB/octave each) */
    public BiquadFilterEffect(Type type, double cutoffHz, int stages, float sampleRate) {
        this.type = type;
        this.stages = Math.max(1, stages);
        double nyquist = sampleRate / 2.0;
        this.cutoffHz = Math.min(Math.max(cutoffHz, 10.0), nyquist * 0.95);
        double w0 = 2 * Math.PI * this.cutoffHz / sampleRate;
        double cos = Math.cos(w0);
        double alpha = Math.sin(w0) / (2 * Math.sqrt(0.5));
        double a0 = 1 + alpha;
        double nb0, nb1, nb2;
        if (type == Type.LOW_PASS) {
            nb0 = (1 - cos) / 2;
            nb1 = 1 - cos;
            nb2 = (1 - cos) / 2;
        } else {
            nb0 = (1 + cos) / 2;
            nb1 = -(1 + cos);
            nb2 = (1 + cos) / 2;
        }
        b0 = (float) (nb0 / a0);
        b1 = (float) (nb1 / a0);
        b2 = (float) (nb2 / a0);
        a1 = (float) (-2 * cos / a0);
        a2 = (float) ((1 - alpha) / a0);
        x1 = new float[this.stages];
        x2 = new float[this.stages];
        y1 = new float[this.stages];
        y2 = new float[this.stages];
    }

    @Override
    public void process(float[] samples, int offset, int length) {
        for (int i = offset, end = offset + length; i < end; i++) {
            float v = samples[i];
            for (int s = 0; s < stages; s++) {
                float y = b0 * v + b1 * x1[s] + b2 * x2[s] - a1 * y1[s] - a2 * y2[s];
                x2[s] = x1[s];
                x1[s] = v;
                y2[s] = y1[s];
                y1[s] = y;
                v = y;
            }
            samples[i] = v;
        }
    }

    @Override
    public void reset() {
        java.util.Arrays.fill(x1, 0f);
        java.util.Arrays.fill(x2, 0f);
        java.util.Arrays.fill(y1, 0f);
        java.util.Arrays.fill(y2, 0f);
    }

    @Override
    public String name() {
        return String.format(Locale.ROOT, "%s(%.0f Hz)", type == Type.LOW_PASS ? "lowpass" : "highpass", cutoffHz);
    }
}
