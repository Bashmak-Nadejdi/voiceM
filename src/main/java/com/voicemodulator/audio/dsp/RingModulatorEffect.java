package com.voicemodulator.audio.dsp;

import java.util.Locale;

/**
 * Multiplies the voice by a sine carrier. Low carriers (30–100 Hz) give the classic
 * metallic sci-fi robot; higher ones (300+ Hz) a bell-like, alien timbre.
 */
public final class RingModulatorEffect implements AudioEffect {

    private final double frequency;
    private final float mix;
    private final double phaseStep;
    private double phase;

    public RingModulatorEffect(double frequency, double mix, float sampleRate) {
        this.frequency = frequency;
        this.mix = (float) Math.min(1.0, Math.max(0.0, mix));
        this.phaseStep = 2 * Math.PI * frequency / sampleRate;
    }

    @Override
    public void process(float[] samples, int offset, int length) {
        for (int i = offset, end = offset + length; i < end; i++) {
            float carrier = (float) Math.sin(phase);
            phase += phaseStep;
            if (phase > 2 * Math.PI) {
                phase -= 2 * Math.PI;
            }
            float dry = samples[i];
            samples[i] = dry * (1f - mix) + dry * carrier * mix;
        }
    }

    @Override
    public void reset() {
        phase = 0;
    }

    @Override
    public String name() {
        return String.format(Locale.ROOT, "ringmod(%.0f Hz, mix %.2f)", frequency, mix);
    }
}
