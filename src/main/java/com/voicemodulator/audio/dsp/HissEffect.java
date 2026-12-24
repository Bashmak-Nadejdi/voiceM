package com.voicemodulator.audio.dsp;

import java.util.Locale;
import java.util.Random;

/**
 * Line noise under the voice, like an old radio or a bad line. It follows the speaker:
 * while nobody talks it fades out, so a muted mic stays silent. Level 1 is noise at 0.1 of full scale.
 */
public final class HissEffect implements AudioEffect {

    private final float level;
    private final float amplitude;
    private final float attack;
    private final float release;
    private final Random random = new Random();
    private float envelope;

    public HissEffect(double level, float sampleRate) {
        this.level = (float) Math.min(1.0, Math.max(0.0, level));
        this.amplitude = 0.1f * this.level;
        this.attack = (float) (1.0 - Math.exp(-1.0 / (0.005 * sampleRate)));
        this.release = (float) (1.0 - Math.exp(-1.0 / (0.15 * sampleRate)));
        reset();
    }

    @Override
    public void process(float[] samples, int offset, int length) {
        for (int i = offset, end = offset + length; i < end; i++) {
            float x = samples[i];
            float a = Math.abs(x);
            envelope += (a - envelope) * (a > envelope ? attack : release);
            float gate = Math.min(1f, envelope * 20f);
            float noise = (random.nextFloat() * 2f - 1f) * amplitude * gate;
            samples[i] = Math.max(-1f, Math.min(1f, x + noise));
        }
    }

    @Override
    public void reset() {
        random.setSeed(0x5155);
        envelope = 0f;
    }

    @Override
    public String name() {
        return String.format(Locale.ROOT, "hiss(%.2f)", level);
    }
}
