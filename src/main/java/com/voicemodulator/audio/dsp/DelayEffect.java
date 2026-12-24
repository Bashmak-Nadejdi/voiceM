package com.voicemodulator.audio.dsp;

import java.util.Arrays;
import java.util.Locale;

/**
 * Feedback delay (echo). Short delays with high feedback give a metallic
 * comb-filter "robot" sound; long delays give distinct echoes.
 */
public final class DelayEffect implements AudioEffect {

    private final int delayMs;
    private final float feedback;
    private final float mix;
    private final float[] line;
    private int pos;

    /**
     * @param delayMs  delay time, &gt; 0
     * @param feedback 0 .. 0.95 (amount of the echo fed back)
     * @param mix      0 (dry) .. 1 (wet only)
     */
    public DelayEffect(int delayMs, double feedback, double mix, float sampleRate) {
        this.delayMs = delayMs;
        this.feedback = (float) Math.min(0.95, Math.max(0.0, feedback));
        this.mix = (float) Math.min(1.0, Math.max(0.0, mix));
        int samples = Math.max(1, Math.round(sampleRate * delayMs / 1000f));
        this.line = new float[samples];
    }

    @Override
    public void process(float[] samples, int offset, int length) {
        for (int i = offset, end = offset + length; i < end; i++) {
            float dry = samples[i];
            float delayed = line[pos];
            line[pos] = dry + delayed * feedback;
            if (++pos == line.length) {
                pos = 0;
            }
            samples[i] = dry * (1f - mix) + delayed * mix;
        }
    }

    @Override
    public void reset() {
        Arrays.fill(line, 0f);
        pos = 0;
    }

    @Override
    public String name() {
        return String.format(Locale.ROOT, "delay(%d ms, fb %.2f, mix %.2f)", delayMs, feedback, mix);
    }
}
