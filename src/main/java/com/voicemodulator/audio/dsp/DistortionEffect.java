package com.voicemodulator.audio.dsp;

import java.util.Locale;

/**
 * Soft-clipping (tanh) distortion. {@code amount} controls both the drive and
 * the wet/dry balance, so 0 is transparent and 1 is fully saturated.
 */
public final class DistortionEffect implements AudioEffect {

    private final float amount;
    private final float drive;
    private final float normalization;

    public DistortionEffect(double amount) {
        this.amount = (float) Math.min(1.0, Math.max(0.0, amount));
        this.drive = 1f + this.amount * 24f;
        this.normalization = (float) (1.0 / Math.tanh(drive)); // keeps a full-scale input at full scale
    }

    @Override
    public void process(float[] samples, int offset, int length) {
        for (int i = offset, end = offset + length; i < end; i++) {
            float x = samples[i];
            float wet = (float) Math.tanh(drive * x) * normalization;
            samples[i] = x * (1f - amount) + wet * amount;
        }
    }

    @Override
    public String name() {
        return String.format(Locale.ROOT, "distortion(%.2f)", amount);
    }
}
