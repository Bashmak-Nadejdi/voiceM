package com.voicemodulator.audio.dsp;

import java.util.Locale;

/** Constant gain in decibels. */
public final class GainEffect implements AudioEffect {

    private final double db;
    private final float factor;

    public GainEffect(double db) {
        this.db = db;
        this.factor = (float) Math.pow(10.0, db / 20.0);
    }

    @Override
    public void process(float[] samples, int offset, int length) {
        for (int i = offset, end = offset + length; i < end; i++) {
            samples[i] *= factor;
        }
    }

    public float factor() {
        return factor;
    }

    @Override
    public String name() {
        return String.format(Locale.ROOT, "gain(%+.1f dB)", db);
    }
}
