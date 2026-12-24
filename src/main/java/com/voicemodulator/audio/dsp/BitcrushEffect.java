package com.voicemodulator.audio.dsp;

import java.util.Locale;

/**
 * Lo-fi "digital" degradation: fewer bits (16 → 4) and a lower effective sample rate
 * (sample-and-hold, up to 1/16). Small amounts add grit to radio voices; large ones sound 8-bit.
 */
public final class BitcrushEffect implements AudioEffect {

    private final float amount;
    private final float levels;
    private final int hold;
    private int counter;
    private float held;

    public BitcrushEffect(double amount) {
        this.amount = (float) Math.min(1.0, Math.max(0.0, amount));
        double bits = 16 - 12 * this.amount;
        this.levels = (float) Math.pow(2, bits - 1);
        this.hold = 1 + Math.round(15 * this.amount * this.amount);
    }

    @Override
    public void process(float[] samples, int offset, int length) {
        for (int i = offset, end = offset + length; i < end; i++) {
            if (counter == 0) {
                held = Math.round(samples[i] * levels) / levels;
            }
            if (++counter >= hold) {
                counter = 0;
            }
            samples[i] = held;
        }
    }

    @Override
    public void reset() {
        counter = 0;
        held = 0f;
    }

    @Override
    public String name() {
        return String.format(Locale.ROOT, "bitcrush(%.2f)", amount);
    }
}
