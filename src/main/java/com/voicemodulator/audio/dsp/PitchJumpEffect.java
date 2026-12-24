package com.voicemodulator.audio.dsp;

import java.util.Locale;
import java.util.Random;

/**
 * The voice randomly jumps between pitches every 120–450 ms: lower, higher, normal.
 * Runs a few fixed pitch shifters in parallel and cross-fades between them (~15 ms),
 * so every jump is clean.
 */
public final class PitchJumpEffect implements AudioEffect {

    private final double semitones;
    private final PitchShiftEffect[] shifters;
    private final double[] gains;
    private final float sampleRate;
    private final double smoothing;
    private final Random random = new Random();
    private float[][] scratch = new float[0][];
    private int target;
    private int countdown;

    public PitchJumpEffect(double semitones, float sampleRate) {
        this.semitones = semitones;
        this.sampleRate = sampleRate;
        double[] steps = {-semitones, -semitones / 2, semitones / 2, semitones};
        shifters = new PitchShiftEffect[steps.length];
        for (int i = 0; i < steps.length; i++) {
            shifters[i] = new PitchShiftEffect(steps[i], sampleRate);
        }
        gains = new double[steps.length + 1]; // last = unshifted
        smoothing = 1.0 - Math.exp(-1.0 / (0.015 * sampleRate));
        reset();
    }

    @Override
    public void process(float[] samples, int offset, int length) {
        if (scratch.length == 0 || scratch[0].length < length) {
            scratch = new float[shifters.length][length];
        }
        for (int s = 0; s < shifters.length; s++) {
            System.arraycopy(samples, offset, scratch[s], 0, length);
            shifters[s].process(scratch[s], 0, length);
        }
        int dry = shifters.length;
        for (int i = 0; i < length; i++) {
            if (--countdown <= 0) {
                target = random.nextInt(gains.length);
                countdown = (int) ((0.12 + random.nextDouble() * 0.33) * sampleRate);
            }
            double out = 0.0;
            for (int g = 0; g < gains.length; g++) {
                gains[g] += ((g == target ? 1.0 : 0.0) - gains[g]) * smoothing;
                out += gains[g] * (g == dry ? samples[offset + i] : scratch[g][i]);
            }
            samples[offset + i] = (float) out;
        }
    }

    @Override
    public void reset() {
        for (PitchShiftEffect s : shifters) {
            s.reset();
        }
        random.setSeed(0x1A2B);
        java.util.Arrays.fill(gains, 0.0);
        target = shifters.length;
        gains[target] = 1.0;
        countdown = (int) (0.2 * sampleRate);
    }

    @Override
    public String name() {
        return String.format(Locale.ROOT, "pitch-jumps(±%.1f st)", semitones);
    }
}
