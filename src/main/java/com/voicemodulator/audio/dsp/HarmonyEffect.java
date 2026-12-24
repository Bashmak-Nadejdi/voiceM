package com.voicemodulator.audio.dsp;

import java.util.Locale;

/**
 * Adds one or two copies of the voice shifted by fixed intervals: an octave below makes a duet
 * with yourself or a demon, +16 and +19 over a chipmunk make a chipmunk choir.
 * An interval of 0 means "no such voice".
 */
public final class HarmonyEffect implements AudioEffect {

    private final double first;
    private final double second;
    private final float mix;
    private final PitchShiftEffect[] voices;
    private float[][] scratch = new float[0][];

    public HarmonyEffect(double firstSemitones, double secondSemitones, double mix, float sampleRate) {
        this.first = firstSemitones;
        this.second = secondSemitones;
        this.mix = (float) Math.min(1.0, Math.max(0.0, mix));
        int count = (first != 0.0 ? 1 : 0) + (second != 0.0 ? 1 : 0);
        voices = new PitchShiftEffect[count];
        int v = 0;
        if (first != 0.0) {
            voices[v++] = new PitchShiftEffect(first, sampleRate);
        }
        if (second != 0.0) {
            voices[v] = new PitchShiftEffect(second, sampleRate);
        }
    }

    @Override
    public void process(float[] samples, int offset, int length) {
        if (voices.length == 0) {
            return;
        }
        if (scratch.length == 0 || scratch[0].length < length) {
            scratch = new float[voices.length][length];
        }
        for (int v = 0; v < voices.length; v++) {
            System.arraycopy(samples, offset, scratch[v], 0, length);
            voices[v].process(scratch[v], 0, length);
        }
        float voiceGain = mix / voices.length;
        float dryGain = 1f - 0.5f * mix;
        for (int i = 0; i < length; i++) {
            float wet = 0f;
            for (float[] voice : scratch) {
                wet += voice[i];
            }
            samples[offset + i] = samples[offset + i] * dryGain + wet * voiceGain;
        }
    }

    @Override
    public void reset() {
        for (PitchShiftEffect v : voices) {
            v.reset();
        }
    }

    @Override
    public String name() {
        return String.format(Locale.ROOT, "harmony(%+.1f/%+.1f st, mix %.2f)", first, second, mix);
    }
}
