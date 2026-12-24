package com.voicemodulator.audio.dsp;

import java.util.Locale;
import java.util.Random;

/**
 * A failing connection: every now and then the voice drops out for 40–250 ms.
 * More amount means more frequent and longer gaps. Gaps fade in and out over 5 ms, so they don't click.
 */
public final class DropoutEffect implements AudioEffect {

    private final double amount;
    private final float sampleRate;
    private final float fadeStep;
    private final Random random = new Random();
    private int countdown;
    private int gapLeft;
    private float level;

    public DropoutEffect(double amount, float sampleRate) {
        this.amount = Math.min(1.0, Math.max(0.0, amount));
        this.sampleRate = sampleRate;
        this.fadeStep = 1f / (0.005f * sampleRate);
        reset();
    }

    @Override
    public void process(float[] samples, int offset, int length) {
        for (int i = offset, end = offset + length; i < end; i++) {
            if (gapLeft > 0) {
                gapLeft--;
                level = Math.max(0f, level - fadeStep);
            } else {
                level = Math.min(1f, level + fadeStep);
                if (--countdown <= 0) {
                    gapLeft = (int) ((0.04 + random.nextDouble() * 0.21 * amount) * sampleRate);
                    countdown = nextPause();
                }
            }
            samples[i] *= level;
        }
    }

    /** Speech between two gaps: 2.5–4.5 s at a small amount, 0.3–0.8 s at full. */
    private int nextPause() {
        double shortest = 2.5 - 2.2 * amount;
        double spread = 2.0 - 1.5 * amount;
        return (int) ((shortest + random.nextDouble() * spread) * sampleRate);
    }

    @Override
    public void reset() {
        random.setSeed(0x0D0F);
        gapLeft = 0;
        level = 1f;
        countdown = nextPause();
    }

    @Override
    public String name() {
        return String.format(Locale.ROOT, "dropout(%.2f)", amount);
    }
}
