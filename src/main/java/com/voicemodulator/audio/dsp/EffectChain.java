package com.voicemodulator.audio.dsp;

import java.util.List;
import java.util.stream.Collectors;

/** Immutable ordered list of effects applied one after another. */
public final class EffectChain implements AudioEffect {

    private static final EffectChain EMPTY = new EffectChain(List.of());

    private final AudioEffect[] effects;

    public EffectChain(List<? extends AudioEffect> effects) {
        this.effects = effects.toArray(new AudioEffect[0]);
    }

    public static EffectChain empty() {
        return EMPTY;
    }

    @Override
    public void process(float[] samples, int offset, int length) {
        for (AudioEffect e : effects) {
            e.process(samples, offset, length);
        }
    }

    @Override
    public void reset() {
        for (AudioEffect e : effects) {
            e.reset();
        }
    }

    public boolean isEmpty() {
        return effects.length == 0;
    }

    public List<AudioEffect> effects() {
        return List.of(effects);
    }

    @Override
    public String name() {
        return isEmpty() ? "clean" : List.of(effects).stream().map(AudioEffect::name).collect(Collectors.joining(" -> "));
    }

    @Override
    public String toString() {
        return "EffectChain[" + name() + "]";
    }
}
