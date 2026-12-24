package com.voicemodulator.audio.dsp;

import com.voicemodulator.model.VoiceCategory;
import com.voicemodulator.model.VoicePreset;
import com.voicemodulator.testutil.TestSupport;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Formant shift, whisper, robot, pitch jumps and stutter. */
class VoiceCharacterEffectsTest {

    private static final float SR = 44_100f;

    /** A buzzy "voice": a band-limited pulse train at {@code f0} through two formant-like resonances. */
    private static float[] voice(double f0, int length) {
        float[] s = new float[length];
        for (int i = 0; i < length; i++) {
            double t = i / (double) SR;
            double v = 0;
            for (int h = 1; h * f0 < 8000; h++) {
                double f = h * f0;
                double env = 1.0 / (1 + Math.pow((f - 700) / 250, 2)) + 0.6 / (1 + Math.pow((f - 1800) / 300, 2));
                v += env * Math.sin(2 * Math.PI * f * t);
            }
            s[i] = (float) (v * 0.15);
        }
        return s;
    }

    private static float[] run(AudioEffect fx, float[] in) {
        float[] s = in.clone();
        for (int off = 0; off < s.length; off += 1024) {
            fx.process(s, off, Math.min(1024, s.length - off));
        }
        return s;
    }

    /** Lag (in samples) of the strongest normalized autocorrelation peak within [minLag, maxLag]. */
    private static int periodOf(float[] s, int from, int minLag, int maxLag) {
        double best = -1;
        int bestLag = -1;
        for (int lag = minLag; lag <= maxLag; lag++) {
            double xc = 0, e = 1e-12;
            for (int i = from; i + lag < s.length; i++) {
                xc += s[i] * s[i + lag];
                e += s[i] * s[i];
            }
            if (xc / e > best) {
                best = xc / e;
                bestLag = lag;
            }
        }
        return bestLag;
    }

    private static double periodicity(float[] s, int from, int lag) {
        double xc = 0, e = 1e-12;
        for (int i = from; i + lag < s.length; i++) {
            xc += s[i] * s[i + lag];
            e += s[i] * s[i];
        }
        return xc / e;
    }

    /** Spectral centroid in Hz over one large frame. */
    private static double centroid(float[] s, int from) {
        int n = 8192;
        Fft fft = new Fft(n);
        double[] re = new double[n];
        double[] im = new double[n];
        for (int i = 0; i < n; i++) {
            re[i] = s[from + i] * (0.5 - 0.5 * Math.cos(2 * Math.PI * i / n));
        }
        fft.forward(re, im);
        double num = 0, den = 0;
        for (int k = 1; k < n / 2; k++) {
            double m = Math.hypot(re[k], im[k]);
            num += m * k * SR / n;
            den += m;
        }
        return num / den;
    }

    private static double rms(float[] s, int from) {
        double sum = 0;
        for (int i = from; i < s.length; i++) {
            sum += s[i] * s[i];
        }
        return Math.sqrt(sum / (s.length - from));
    }

    private static String names(EffectChain chain) {
        return chain.effects().stream().map(AudioEffect::name).collect(java.util.stream.Collectors.joining(","));
    }

    @Test
    void fftRoundTripIsLossless() {
        Fft fft = new Fft(256);
        double[] re = new double[256];
        double[] im = new double[256];
        for (int i = 0; i < 256; i++) {
            re[i] = Math.sin(i * 0.37) + (i % 7) * 0.1;
        }
        double[] orig = re.clone();
        fft.forward(re, im);
        fft.inverse(re, im);
        for (int i = 0; i < 256; i++) {
            assertEquals(orig[i], re[i], 1e-9);
            assertEquals(0.0, im[i], 1e-9);
        }
    }

    @Test
    void neutralSpectralStageReconstructsTheInput() {
        float[] in = voice(150, 44_100);
        float[] out = run(new SpectralVoiceEffect(1.0, 0, 0, SR), in);
        int latency = 1024; // one frame
        double err = 0;
        for (int i = 4096; i < in.length; i++) {
            double d = out[i] - in[i - latency];
            err += d * d;
        }
        assertTrue(Math.sqrt(err / (in.length - 4096)) < 1e-6, "perfect reconstruction after one frame");
    }

    @Test
    void formantShiftMovesTheTimbreButKeepsThePitch() {
        float[] in = voice(150, 44_100);
        float[] up = run(new SpectralVoiceEffect(SpectralVoiceEffect.ratioOf(5), 0, 0, SR), in);
        float[] down = run(new SpectralVoiceEffect(SpectralVoiceEffect.ratioOf(-5), 0, 0, SR), in);

        int period = Math.round(SR / 150); // 294
        assertEquals(period, periodOf(up, 8000, 150, 450), 2, "pitch is unchanged when the timbre goes up");
        assertEquals(period, periodOf(down, 8000, 150, 450), 2, "pitch is unchanged when the timbre goes down");

        double c = centroid(in, 8000);
        assertTrue(centroid(up, 8000) > c * 1.15, "brighter: " + centroid(up, 8000) + " vs " + c);
        assertTrue(centroid(down, 8000) < c * 0.87, "darker: " + centroid(down, 8000) + " vs " + c);
    }

    @Test
    void robotSpeaksOnOneFlatPitchWhateverTheInput() {
        for (double f0 : new double[]{110, 230}) {
            float[] out = run(new SpectralVoiceEffect(1.0, 0, 1.0, SR), voice(f0, 44_100));
            assertEquals(256, periodOf(out, 8000, 150, 450), 2, "buzz at sampleRate / hop for f0=" + f0);
            assertTrue(rms(out, 8000) > 0.02, "robot is not silent");
        }
    }

    @Test
    void whisperRemovesThePitch() {
        float[] in = voice(150, 44_100);
        float[] out = run(new SpectralVoiceEffect(1.0, 1.0, 0, SR), in);
        int period = Math.round(SR / 150);
        assertTrue(periodicity(in, 8000, period) > 0.9);
        assertTrue(periodicity(out, 8000, period) < 0.4, "breathy, no clear pitch: " + periodicity(out, 8000, period));
        assertTrue(rms(out, 8000) > rms(in, 8000) * 0.4, "still audible");
    }

    @Test
    void pitchJumpsChangeThePitchOverTime() {
        float[] in = TestSupport.sine(SR, 200, 44_100 * 3, 0.5);
        float[] out = run(new PitchJumpEffect(7, SR), in);
        java.util.Set<Integer> periods = new java.util.TreeSet<>();
        for (int start = 8000; start + 4000 < out.length; start += 2205) {
            float[] seg = Arrays.copyOfRange(out, start, start + 4000);
            periods.add((int) Math.round(SR / (double) periodOf(seg, 0, 60, 400) / 10.0) * 10);
        }
        assertTrue(periods.size() >= 3, "several different pitches: " + periods);
        for (float v : out) {
            assertTrue(Float.isFinite(v) && Math.abs(v) < 1.5f);
        }
    }

    @Test
    void stutterRepeatsChunksAndIsDeterministic() {
        float[] in = new float[(int) SR * 4];
        for (int i = 0; i < in.length; i++) {
            in[i] = (float) Math.sin(i * 0.001 * (1 + i / 20000.0)); // a sweep: no two moments are alike
        }
        StutterEffect fx = new StutterEffect(1.0, SR);
        float[] a = run(fx, in);
        fx.reset();
        float[] b = run(fx, in);
        assertTrue(Arrays.equals(a, b), "same output after reset");

        int differing = 0;
        for (int i = 0; i < in.length; i++) {
            if (Math.abs(a[i] - in[i]) > 1e-3) {
                differing++;
            }
        }
        assertTrue(differing > in.length / 10, "a lot of glitching at full amount: " + differing);
        assertTrue(differing < in.length * 9 / 10, "live speech still gets through: " + differing);
    }

    @Test
    void timbreFollowsPitchOnlyWhenThePresetSaysSo() {
        PresetEffectMapper mapper = PresetEffectMapper.withDefaults();
        VoicePreset chipmunk = new VoicePreset("c", VoiceCategory.CUSTOM).withPitch(12).withFormant(12);
        VoicePreset woman = new VoicePreset("w", VoiceCategory.CUSTOM).withPitch(6).withFormant(3);
        VoicePreset helium = new VoicePreset("h", VoiceCategory.CUSTOM).withFormant(8);

        assertEquals("pitch(+12.0 st)", names(mapper.buildChain(chipmunk, SR)));
        assertEquals("pitch(+6.0 st),voice(formant ×0.84)", names(mapper.buildChain(woman, SR)));
        assertEquals("voice(formant ×1.59)", names(mapper.buildChain(helium, SR)));
        assertFalse(helium.isNeutral());
    }

    @Test
    void allNewEffectsTogetherStayFinite() {
        VoicePreset p = new VoicePreset("all", VoiceCategory.CUSTOM)
                .withPitch(-12).withFormant(12).withWhisper(0.5).withRobot(0.5)
                .withPitchJump(VoicePreset.MAX_PITCH_JUMP).withStutter(1).withGain(30);
        float[] s = voice(120, 44_100 * 2);
        EffectChain chain = PresetEffectMapper.withDefaults().buildChain(p, SR);
        for (int off = 0; off < s.length; off += 512) {
            chain.process(s, off, Math.min(512, s.length - off));
        }
        for (float v : s) {
            assertTrue(Float.isFinite(v));
        }
    }
}
