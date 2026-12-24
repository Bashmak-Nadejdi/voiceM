package com.voicemodulator.audio.dsp;

import com.voicemodulator.model.VoiceCategory;
import com.voicemodulator.model.VoicePreset;
import com.voicemodulator.testutil.TestSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EffectsTest {

    private static final float SR = 44_100f;

    @ParameterizedTest(name = "pitch {0} semitones")
    @ValueSource(doubles = {12, 7, 3, -3, -7, -12})
    void pitchShiftOfPureToneIsAccurate(double semitones) {
        float[] s = TestSupport.sine(SR, 220, 44_100, 0.5);
        new PitchShiftEffect(semitones, SR).process(s, 0, s.length);
        double expected = 220 * Math.pow(2, semitones / 12);
        double got = TestSupport.peakFrequency(s, SR, 4096, 50, 1000);
        assertEquals(expected, got, expected * 0.02);
    }

    @ParameterizedTest(name = "voice-like signal shifted {0} semitones")
    @ValueSource(doubles = {5, -5})
    void pitchShiftOfHarmonicSignalMovesFundamental(double semitones) {
        float[] s = new float[44_100];
        for (int h = 1; h <= 6; h++) {
            float[] partial = TestSupport.sine(SR, 150 * h, s.length, 0.3 / h);
            for (int i = 0; i < s.length; i++) {
                s[i] += partial[i];
            }
        }
        new PitchShiftEffect(semitones, SR).process(s, 0, s.length);
        double expected = 150 * Math.pow(2, semitones / 12);
        assertEquals(expected, TestSupport.peakFrequency(s, SR, 4096, 60, 260), expected * 0.02);
    }

    @Test
    void pitchShiftKeepsLevelAndIsFastEnoughForRealTime() {
        float[] s = TestSupport.sine(SR, 220, 44_100, 0.5);
        long t0 = System.nanoTime();
        new PitchShiftEffect(24, SR).process(s, 0, s.length); // worst case: most splices per second
        long ms = (System.nanoTime() - t0) / 1_000_000;
        assertTrue(ms < 500, "1 s of audio took " + ms + " ms");
        float peak = TestSupport.maxAbs(s, 4096, s.length);
        assertTrue(peak > 0.3 && peak < 0.75, "output level " + peak);
    }

    @Test
    void pitchShiftProcessesInChunksLikeInOneGo() {
        float[] whole = TestSupport.sine(SR, 300, 8192, 0.5);
        float[] chunked = whole.clone();
        new PitchShiftEffect(4, SR).process(whole, 0, whole.length);
        PitchShiftEffect fx = new PitchShiftEffect(4, SR);
        for (int off = 0; off < chunked.length; off += 512) {
            fx.process(chunked, off, 512);
        }
        assertArrayEquals(whole, chunked, "state must carry across blocks");
    }

    @Test
    void delayProducesDecayingEchoes() {
        float[] imp = new float[2000];
        imp[0] = 1f;
        new DelayEffect(10, 0.5, 1.0, SR).process(imp, 0, imp.length);
        assertEquals(0f, imp[0], 1e-6, "fully wet: no dry signal");
        assertEquals(1f, imp[441], 1e-6);
        assertEquals(0.5f, imp[882], 1e-6);
        assertEquals(0.25f, imp[1323], 1e-6);
    }

    @Test
    void delayMixBlendsDryAndWet() {
        float[] imp = new float[1000];
        imp[0] = 1f;
        new DelayEffect(10, 0.0, 0.25, SR).process(imp, 0, imp.length);
        assertEquals(0.75f, imp[0], 1e-6);
        assertEquals(0.25f, imp[441], 1e-6);
        assertEquals(0f, imp[882], 1e-6, "no feedback: single echo");
    }

    @Test
    void gainInDecibels() {
        float[] s = {0.1f, -0.2f};
        new GainEffect(20).process(s, 0, 2);
        assertEquals(1.0f, s[0], 1e-5);
        assertEquals(-2.0f, s[1], 1e-5);
        assertEquals(0.5f, new GainEffect(-6.0206).factor(), 1e-4);
    }

    @Test
    void distortionIsTransparentAtZeroAndBoundedAtMax() {
        float[] s = TestSupport.sine(SR, 440, 1000, 0.8);
        float[] copy = s.clone();
        new DistortionEffect(0).process(copy, 0, copy.length);
        assertArrayEquals(s, copy, 1e-6f);

        new DistortionEffect(1).process(s, 0, s.length);
        assertTrue(TestSupport.maxAbs(s, 0, s.length) <= 1.0001f);
        float[] quiet = {0.05f};
        new DistortionEffect(1).process(quiet, 0, 1);
        assertTrue(quiet[0] > 0.5f, "small signals are driven hard: " + quiet[0]);
    }

    @Test
    void reverbTailDecays() {
        float[] s = new float[44_100 * 4];
        System.arraycopy(TestSupport.sine(SR, 440, 4410, 0.8), 0, s, 0, 4410); // 0.1 s burst, then silence
        new ReverbEffect(1.0, SR).process(s, 0, s.length);
        float early = TestSupport.maxAbs(s, 4410, 44_100);
        float late = TestSupport.maxAbs(s, 44_100 * 3, s.length);
        assertTrue(early > 0.01f, "reverb produces a tail: " + early);
        assertTrue(late < early / 20, "tail decays: early " + early + ", late " + late);
    }

    @Test
    void resetClearsState() {
        DelayEffect d = new DelayEffect(5, 0.9, 1, SR);
        float[] imp = new float[100];
        imp[0] = 1f;
        d.process(imp, 0, imp.length);
        d.reset();
        float[] silence = new float[1000];
        d.process(silence, 0, silence.length);
        assertEquals(0f, TestSupport.maxAbs(silence, 0, silence.length));
    }

    // ---- preset mapping ----

    @Test
    void neutralOrMissingPresetGivesEmptyChain() {
        PresetEffectMapper m = PresetEffectMapper.withDefaults();
        assertTrue(m.buildChain(null, SR).isEmpty());
        assertTrue(m.buildChain(new VoicePreset("Clean", VoiceCategory.CUSTOM), SR).isEmpty());
        assertEquals("clean", EffectChain.empty().name());
    }

    @Test
    void chainOrderFollowsRegistration() {
        VoicePreset all = new VoicePreset("All", VoiceCategory.CUSTOM)
                .withPitch(3).withFormant(3).withDistortion(0.2).withDelay(100, 0.3, 0.4).withReverb(0.5).withGain(2);
        List<String> names = PresetEffectMapper.withDefaults().buildChain(all, SR).effects().stream()
                .map(AudioEffect::name).map(n -> n.substring(0, n.indexOf('('))).toList();
        assertEquals(List.of("pitch", "distortion", "delay", "reverb", "gain"), names);
    }

    @Test
    void delayWithoutMixIsSkipped() {
        VoicePreset p = new VoicePreset("x", VoiceCategory.CUSTOM).withDelay(300, 0.5, 0);
        assertTrue(PresetEffectMapper.withDefaults().buildChain(p, SR).isEmpty());
    }

    @Test
    void customEffectsCanBeRegistered() {
        AudioEffect invert = new AudioEffect() {
            @Override
            public void process(float[] samples, int offset, int length) {
                for (int i = offset; i < offset + length; i++) {
                    samples[i] = -samples[i];
                }
            }

            @Override
            public String name() {
                return "invert";
            }
        };
        PresetEffectMapper m = PresetEffectMapper.withDefaults().register((preset, sr) -> Optional.of(invert));
        EffectChain chain = m.buildChain(new VoicePreset("x", VoiceCategory.CUSTOM).withGain(6.0206), SR);
        assertEquals("gain(+6.0 dB) -> invert", chain.name());
        float[] s = {0.25f};
        chain.process(s, 0, 1);
        assertEquals(-0.5f, s[0], 1e-4);
    }

    @Test
    void everySeedLikeExtremePresetStaysFinite() {
        VoicePreset extreme = new VoicePreset("Max", VoiceCategory.CUSTOM)
                .withPitch(-24).withGain(30).withDistortion(1).withDelay(2000, 0.95, 1).withReverb(1)
                .withBand(VoicePreset.MAX_LOW_CUT_HZ, VoicePreset.MAX_HIGH_CUT_HZ)
                .withRingMod(VoicePreset.MAX_RING_MOD_HZ, 1).withTremolo(VoicePreset.MAX_TREMOLO_HZ, 1)
                .withVibrato(VoicePreset.MAX_VIBRATO_HZ, 1).withChorus(1).withBitcrush(1)
                .withHarmony(VoicePreset.MIN_HARMONY, VoicePreset.MAX_HARMONY, 1)
                .withFlanger(VoicePreset.MAX_FLANGER_HZ, 1).withDropout(1).withHiss(1);
        float[] s = TestSupport.sine(SR, 200, 44_100, 0.9);
        PresetEffectMapper.withDefaults().buildChain(extreme, SR).process(s, 0, s.length);
        for (float v : s) {
            assertTrue(Float.isFinite(v));
        }
    }

    // ---- tone and modulation effects ----

    private static double rms(float[] s, int from) {
        double sum = 0;
        for (int i = from; i < s.length; i++) {
            sum += s[i] * s[i];
        }
        return Math.sqrt(sum / (s.length - from));
    }

    @Test
    void lowPassKeepsLowsAndCutsHighs() {
        float[] low = TestSupport.sine(SR, 150, 22_050, 0.5);
        float[] high = TestSupport.sine(SR, 6_000, 22_050, 0.5);
        new BiquadFilterEffect(BiquadFilterEffect.Type.LOW_PASS, 800, 2, SR).process(low, 0, low.length);
        new BiquadFilterEffect(BiquadFilterEffect.Type.LOW_PASS, 800, 2, SR).process(high, 0, high.length);
        assertEquals(0.5 / Math.sqrt(2), rms(low, 2_000), 0.02, "passband is untouched");
        assertTrue(rms(high, 2_000) < 0.005, "6 kHz is ~60 dB down: " + rms(high, 2_000));
    }

    @Test
    void highPassCutsLowsAndKeepsHighs() {
        float[] low = TestSupport.sine(SR, 60, 22_050, 0.5);
        float[] high = TestSupport.sine(SR, 3_000, 22_050, 0.5);
        new BiquadFilterEffect(BiquadFilterEffect.Type.HIGH_PASS, 600, 2, SR).process(low, 0, low.length);
        new BiquadFilterEffect(BiquadFilterEffect.Type.HIGH_PASS, 600, 2, SR).process(high, 0, high.length);
        assertTrue(rms(low, 2_000) < 0.005, "60 Hz is removed: " + rms(low, 2_000));
        assertEquals(0.5 / Math.sqrt(2), rms(high, 2_000), 0.02);
    }

    @Test
    void ringModulationMovesToneToSumAndDifferenceFrequencies() {
        float[] s = TestSupport.sine(SR, 500, 44_100, 0.5);
        new RingModulatorEffect(200, 1, SR).process(s, 0, s.length);
        double peak = TestSupport.peakFrequency(s, SR, 4096, 100, 1000);
        assertTrue(Math.abs(peak - 300) < 15 || Math.abs(peak - 700) < 15, "expected 300 or 700 Hz, got " + peak);
    }

    @Test
    void tremoloSwingsTheVolume() {
        float[] s = new float[44_100];
        java.util.Arrays.fill(s, 0.5f);
        new TremoloEffect(5, 1, SR).process(s, 0, s.length);
        float min = 1, max = 0;
        for (float v : s) {
            min = Math.min(min, v);
            max = Math.max(max, v);
        }
        assertEquals(0.0, min, 1e-3);
        assertEquals(0.5, max, 1e-3);
    }

    @Test
    void vibratoAndChorusKeepTheLevelRoughlyTheSame() {
        float[] a = TestSupport.sine(SR, 300, 44_100, 0.5);
        float[] b = a.clone();
        new VibratoEffect(5, 1, SR).process(a, 0, a.length);
        new ChorusEffect(1, SR).process(b, 0, b.length);
        assertEquals(0.5 / Math.sqrt(2), rms(a, 2_000), 0.03);
        double chorus = rms(b, 4_000);
        assertTrue(chorus > 0.15 && chorus < 0.5, "chorus level " + chorus);
    }

    @Test
    void bitcrushQuantizesAndHoldsSamples() {
        float[] s = TestSupport.sine(SR, 440, 1_000, 0.5);
        new BitcrushEffect(1).process(s, 0, s.length);
        // 4 bits -> multiples of 1/8; hold of 16 samples
        for (int i = 0; i < s.length; i++) {
            assertEquals(0, (s[i] * 8) % 1, 1e-5);
            assertEquals(s[i - i % 16], s[i], 0f);
        }
    }

    @Test
    void newEffectsJoinTheChainInOrderAndNeutralOnesAreSkipped() {
        VoicePreset p = new VoicePreset("x", VoiceCategory.CUSTOM)
                .withPitch(-3).withFormant(-3).withVibrato(5, 0.3).withChorus(0.4).withRingMod(100, 0.5).withBitcrush(0.2)
                .withBand(300, 3400).withTremolo(6, 0.5).withReverb(0.2)
                .withRingMod(0, 0.5); // rate 0 = off even with a mix
        assertEquals("pitch(-3.0 st) -> vibrato(5.0 Hz, 0.30) -> chorus(mix 0.40) -> bitcrush(0.20) "
                        + "-> highpass(300 Hz) -> lowpass(3400 Hz) -> tremolo(6.0 Hz, 0.50) -> reverb(mix 0.20)",
                PresetEffectMapper.withDefaults().buildChain(p, SR).name());
    }
}

