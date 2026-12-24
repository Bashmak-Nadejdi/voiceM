package com.voicemodulator.audio.dsp;

import com.voicemodulator.model.VoicePreset;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Turns a {@link VoicePreset} into an {@link EffectChain}.
 * <p>
 * Each registered {@link EffectProvider} inspects the preset and contributes
 * zero or one effect; the chain order is the registration order. Neutral
 * parameters produce no effect, so a "clean" preset costs nothing.
 * New effects plug in via {@link #register(EffectProvider)} without touching the engine.
 */
public final class PresetEffectMapper {

    /** Creates an effect for a preset at a sample rate, or empty if the preset doesn't need it. */
    @FunctionalInterface
    public interface EffectProvider {
        Optional<AudioEffect> create(VoicePreset preset, float sampleRate);
    }

    private final List<EffectProvider> providers = new CopyOnWriteArrayList<>();

    /**
     * Default order: pitch → voice character (formant, whisper, robot) → pitch jumps → harmony → vibrato → chorus → flanger → ring mod
     * → distortion → bitcrush → high-pass → low-pass → tremolo → stutter → dropout → hiss → delay → reverb → gain. Tone shaping comes before the room, so echoes and reverb
     * sound like the space around the (already transformed) voice.
     */
    public static PresetEffectMapper withDefaults() {
        return new PresetEffectMapper()
                .register((p, sr) -> p.getPitchSemitones() == 0.0
                        ? Optional.empty()
                        : Optional.of(new PitchShiftEffect(p.getPitchSemitones(), sr)))
                .register(PresetEffectMapper::voiceCharacter)
                .register((p, sr) -> p.getPitchJump() <= 0.0
                        ? Optional.empty()
                        : Optional.of(new PitchJumpEffect(p.getPitchJump(), sr)))
                .register((p, sr) -> p.getHarmonyMix() <= 0.0
                        || (p.getHarmony1Semitones() == 0.0 && p.getHarmony2Semitones() == 0.0)
                        ? Optional.empty()
                        : Optional.of(new HarmonyEffect(p.getHarmony1Semitones(), p.getHarmony2Semitones(),
                                p.getHarmonyMix(), sr)))
                .register((p, sr) -> p.getVibratoHz() <= 0.0 || p.getVibratoDepth() <= 0.0
                        ? Optional.empty()
                        : Optional.of(new VibratoEffect(p.getVibratoHz(), p.getVibratoDepth(), sr)))
                .register((p, sr) -> p.getChorusMix() <= 0.0
                        ? Optional.empty()
                        : Optional.of(new ChorusEffect(p.getChorusMix(), sr)))
                .register((p, sr) -> p.getFlangerHz() <= 0.0 || p.getFlangerMix() <= 0.0
                        ? Optional.empty()
                        : Optional.of(new FlangerEffect(p.getFlangerHz(), p.getFlangerMix(), sr)))
                .register((p, sr) -> p.getRingModHz() <= 0.0 || p.getRingModMix() <= 0.0
                        ? Optional.empty()
                        : Optional.of(new RingModulatorEffect(p.getRingModHz(), p.getRingModMix(), sr)))
                .register((p, sr) -> p.getDistortion() <= 0.0
                        ? Optional.empty()
                        : Optional.of(new DistortionEffect(p.getDistortion())))
                .register((p, sr) -> p.getBitcrush() <= 0.0
                        ? Optional.empty()
                        : Optional.of(new BitcrushEffect(p.getBitcrush())))
                .register((p, sr) -> p.getLowCutHz() <= 0.0
                        ? Optional.empty()
                        : Optional.of(new BiquadFilterEffect(BiquadFilterEffect.Type.HIGH_PASS, p.getLowCutHz(), 2, sr)))
                .register((p, sr) -> p.getHighCutHz() <= 0.0
                        ? Optional.empty()
                        : Optional.of(new BiquadFilterEffect(BiquadFilterEffect.Type.LOW_PASS, p.getHighCutHz(), 2, sr)))
                .register((p, sr) -> p.getTremoloHz() <= 0.0 || p.getTremoloDepth() <= 0.0
                        ? Optional.empty()
                        : Optional.of(new TremoloEffect(p.getTremoloHz(), p.getTremoloDepth(), sr)))
                .register((p, sr) -> p.getStutter() <= 0.0
                        ? Optional.empty()
                        : Optional.of(new StutterEffect(p.getStutter(), sr)))
                .register((p, sr) -> p.getDropout() <= 0.0
                        ? Optional.empty()
                        : Optional.of(new DropoutEffect(p.getDropout(), sr)))
                .register((p, sr) -> p.getHiss() <= 0.0
                        ? Optional.empty()
                        : Optional.of(new HissEffect(p.getHiss(), sr)))
                .register((p, sr) -> p.getDelayMs() <= 0 || p.getDelayMix() <= 0.0
                        ? Optional.empty()
                        : Optional.of(new DelayEffect(p.getDelayMs(), p.getDelayFeedback(), p.getDelayMix(), sr)))
                .register((p, sr) -> p.getReverbMix() <= 0.0
                        ? Optional.empty()
                        : Optional.of(new ReverbEffect(p.getReverbMix(), sr)))
                .register((p, sr) -> p.getGainDb() == 0.0
                        ? Optional.empty()
                        : Optional.of(new GainEffect(p.getGainDb())));
    }

    /**
     * The pitch shifter moves the timbre along with the pitch (that is what makes a chipmunk).
     * The preset's formant value is the timbre the listener should hear, so the spectral stage
     * shifts the envelope by the difference.
     */
    private static Optional<AudioEffect> voiceCharacter(VoicePreset p, float sampleRate) {
        double formantDelta = p.getFormantSemitones() - p.getPitchSemitones();
        if (Math.abs(formantDelta) < 0.05 && p.getWhisper() <= 0.0 && p.getRobot() <= 0.0) {
            return Optional.empty();
        }
        return Optional.of(new SpectralVoiceEffect(SpectralVoiceEffect.ratioOf(formantDelta),
                p.getWhisper(), p.getRobot(), sampleRate));
    }

    public PresetEffectMapper register(EffectProvider provider) {
        providers.add(provider);
        return this;
    }

    /** @param preset the preset, or {@code null} for a clean voice (empty chain) */
    public EffectChain buildChain(VoicePreset preset, float sampleRate) {
        if (preset == null) {
            return EffectChain.empty();
        }
        List<AudioEffect> effects = new ArrayList<>();
        for (EffectProvider provider : providers) {
            provider.create(preset, sampleRate).ifPresent(effects::add);
        }
        return new EffectChain(effects);
    }
}
