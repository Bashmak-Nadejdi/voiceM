package com.voicemodulator.audio.dsp;

import java.util.Locale;
import java.util.Random;

/**
 * "Bad connection" glitches: every now and then the last 50–160 ms of speech get stuck
 * and repeat a few times ("при-при-при-вет"), sometimes backwards. Live input during a
 * glitch is dropped, just like on a lagging call. More amount = more frequent, longer glitches.
 */
public final class StutterEffect implements AudioEffect {

    private final double amount;
    private final float sampleRate;
    private final float[] history;
    private final float[] grain;
    private final int fade;
    private final Random random = new Random();
    private int writePos;
    private int countdown;
    private int grainLength;
    private int repeatsLeft;
    private int grainPos;
    private boolean reversed;
    private int liveFadeIn;

    public StutterEffect(double amount, float sampleRate) {
        this.amount = Math.max(0.0, Math.min(1.0, amount));
        this.sampleRate = sampleRate;
        this.history = new float[(int) (0.2 * sampleRate)];
        this.grain = new float[history.length];
        this.fade = Math.max(8, (int) (0.003 * sampleRate));
        reset();
    }

    @Override
    public void process(float[] samples, int offset, int length) {
        for (int i = offset, end = offset + length; i < end; i++) {
            float in = samples[i];
            history[writePos] = in;
            writePos = (writePos + 1) % history.length;

            if (repeatsLeft > 0) {
                int idx = reversed ? grainLength - 1 - grainPos : grainPos;
                samples[i] = grain[idx] * edge(grainPos, grainLength);
                if (++grainPos >= grainLength) {
                    grainPos = 0;
                    if (--repeatsLeft == 0) {
                        liveFadeIn = fade;
                        scheduleNext();
                    }
                }
                continue;
            }
            if (liveFadeIn > 0) {
                samples[i] = in * (1f - liveFadeIn / (float) fade);
                liveFadeIn--;
            }
            if (--countdown <= 0) {
                startGlitch();
            }
        }
    }

    private void startGlitch() {
        grainLength = (int) ((0.05 + random.nextDouble() * (0.04 + 0.07 * amount)) * sampleRate);
        grainLength = Math.min(grainLength, history.length);
        for (int j = 0; j < grainLength; j++) {
            grain[j] = history[Math.floorMod(writePos - grainLength + j, history.length)];
        }
        repeatsLeft = 2 + random.nextInt(1 + (int) Math.round(4 * amount));
        reversed = random.nextDouble() < 0.35 * amount;
        grainPos = 0;
    }

    private float edge(int pos, int len) {
        if (pos < fade) {
            return pos / (float) fade;
        }
        if (pos >= len - fade) {
            return (len - 1 - pos) / (float) fade;
        }
        return 1f;
    }

    private void scheduleNext() {
        double mean = 2.5 - 2.1 * amount; // 2.5 s apart at low amount, 0.4 s at full
        countdown = (int) (mean * (0.5 + random.nextDouble()) * sampleRate);
    }

    @Override
    public void reset() {
        java.util.Arrays.fill(history, 0f);
        writePos = 0;
        repeatsLeft = 0;
        liveFadeIn = 0;
        random.setSeed(0xC0FFEE);
        scheduleNext();
    }

    @Override
    public String name() {
        return String.format(Locale.ROOT, "stutter(%.2f)", amount);
    }
}
