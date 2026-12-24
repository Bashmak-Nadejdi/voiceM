package com.voicemodulator.audio.dsp;

import com.voicemodulator.model.VoiceCategory;
import com.voicemodulator.model.VoicePreset;
import com.voicemodulator.repository.Database;
import com.voicemodulator.testutil.TestSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The "Базовые" catalog and the effects only it uses so far: harmony, flanger, dropouts, hiss. */
class BasicVoicesTest {

    private static final float SR = 48_000f;

    @TempDir
    Path dir;

    /** A buzzy vowel: 150 Hz with five harmonics, closer to speech than a sine. */
    private static float[] voice(int samples) {
        float[] s = new float[samples];
        for (int h = 1; h <= 6; h++) {
            float[] partial = TestSupport.sine(SR, 150 * h, samples, 0.3 / h);
            for (int i = 0; i < samples; i++) {
                s[i] += partial[i];
            }
        }
        return s;
    }

    private static double rms(float[] s, int from, int to) {
        double sum = 0;
        for (int i = from; i < to; i++) {
            sum += s[i] * s[i];
        }
        return Math.sqrt(sum / (to - from));
    }

    private static void runInBlocks(AudioEffect e, float[] s) {
        for (int off = 0; off < s.length; off += 480) {
            e.process(s, off, Math.min(480, s.length - off));
        }
    }

    @Test
    void everyBasicVoiceIsShippedAudibleBoundedAndQuietAfterTheSpeaker() {
        Database db = TestSupport.openDatabase(dir);
        List<VoicePreset> basic = db.presets().findBuiltIn().stream()
                .filter(p -> p.getCategory() == VoiceCategory.BASIC).toList();
        assertEquals(26, basic.size());

        PresetEffectMapper mapper = PresetEffectMapper.withDefaults();
        for (VoicePreset p : basic) {
            assertTrue(!p.isNeutral(), p.getName() + " changes nothing");
            float[] s = new float[(int) (SR * 3)];
            System.arraycopy(voice((int) SR), 0, s, 0, (int) SR);
            runInBlocks(mapper.buildChain(p, SR), s);

            for (float x : s) {
                assertTrue(Float.isFinite(x) && Math.abs(x) <= 1.5f, p.getName() + " blew up: " + x);
            }
            double talking = rms(s, (int) (SR * 0.2), (int) SR);
            assertTrue(talking > 0.02, p.getName() + " is nearly silent: " + talking);
            float tail = TestSupport.maxAbs(s, (int) (SR * 2.5), s.length);
            assertTrue(tail < 0.01, p.getName() + " still sounds 1.5 s after the speaker stopped: " + tail);
        }
    }

    @Test
    void harmonyAddsAVoiceAnOctaveBelow() {
        float[] s = TestSupport.sine(SR, 440, (int) SR, 0.4);
        new HarmonyEffect(-12, 0, 1.0, SR).process(s, 0, s.length);
        double low = TestSupport.peakFrequency(s, SR, 8192, 150, 300);
        assertEquals(220, low, 220 * 0.03);
        double high = TestSupport.peakFrequency(s, SR, 8192, 300, 600);
        assertEquals(440, high, 440 * 0.03, "the original voice stays");
    }

    @Test
    void harmonyWithoutIntervalsLeavesTheVoiceAlone() {
        float[] s = voice(4800);
        float[] before = s.clone();
        new HarmonyEffect(0, 0, 0.8, SR).process(s, 0, s.length);
        org.junit.jupiter.api.Assertions.assertArrayEquals(before, s);
    }

    @Test
    void flangerKeepsTheLevelAndProcessesInChunksLikeInOneGo() {
        float[] whole = voice((int) SR);
        float[] chunked = whole.clone();
        double before = rms(whole, 0, whole.length);
        new FlangerEffect(0.25, 0.9, SR).process(whole, 0, whole.length);
        runInBlocks(new FlangerEffect(0.25, 0.9, SR), chunked);
        org.junit.jupiter.api.Assertions.assertArrayEquals(whole, chunked, 1e-6f);
        double after = rms(whole, 4800, whole.length);
        assertTrue(after > before * 0.4 && after < before * 1.6, before + " -> " + after);
    }

    @Test
    void dropoutsCutTheVoiceNowAndThen() {
        float[] s = voice((int) (SR * 10));
        new DropoutEffect(1.0, SR).process(s, 0, s.length);
        int silentBlocks = 0;
        int block = (int) (SR / 100); // 10 ms
        for (int off = 0; off + block <= s.length; off += block) {
            if (TestSupport.maxAbs(s, off, off + block) < 1e-4f) {
                silentBlocks++;
            }
        }
        assertTrue(silentBlocks >= 10, "only " + silentBlocks + " silent 10 ms blocks in 10 s");
        assertTrue(silentBlocks < 500, "the voice is mostly gone: " + silentBlocks);
    }

    @Test
    void hissIsHeardUnderTheVoiceButNotInSilence() {
        HissEffect hiss = new HissEffect(1.0, SR);
        float[] quiet = new float[(int) SR];
        hiss.process(quiet, 0, quiet.length);
        assertEquals(0f, TestSupport.maxAbs(quiet, 0, quiet.length));

        float[] s = voice((int) SR);
        float[] dry = s.clone();
        new HissEffect(1.0, SR).process(s, 0, s.length);
        double noise = 0;
        for (int i = 4800; i < s.length; i++) {
            noise += (s[i] - dry[i]) * (s[i] - dry[i]);
        }
        noise = Math.sqrt(noise / (s.length - 4800));
        assertTrue(noise > 0.02 && noise < 0.1, "noise rms " + noise);
    }
}
