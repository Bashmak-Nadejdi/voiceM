package com.voicemodulator.audio;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutoGainTest {

    private static float[] sine(float amp, int n, float sr) {
        float[] s = new float[n];
        for (int i = 0; i < n; i++) {
            s[i] = (float) (amp * Math.sin(2 * Math.PI * 220 * i / sr));
        }
        return s;
    }

    @Test
    void normalizeBoostsQuietRecordingToTarget() {
        float[] out = AutoGain.normalize(sine(0.05f, 48000, 48000));
        float peak = PcmConverter.peak(out, out.length);
        assertTrue(peak > 0.75f && peak <= 1f, "peak " + peak);
    }

    @Test
    void normalizeLeavesSilenceAlone() {
        float[] out = AutoGain.normalize(new float[1000]);
        assertEquals(0f, PcmConverter.peak(out, out.length));
    }

    @Test
    void liveAgcRaisesQuietVoiceWithoutClipping() {
        float sr = 48000;
        AutoGain agc = new AutoGain(sr);
        float[] s = sine(0.05f, (int) sr * 4, sr);
        agc.process(s, s.length);
        float lastSecondPeak = 0;
        for (int i = s.length - (int) sr; i < s.length; i++) {
            lastSecondPeak = Math.max(lastSecondPeak, Math.abs(s[i]));
        }
        assertTrue(lastSecondPeak > 0.6f && lastSecondPeak <= 1f, "peak " + lastSecondPeak);
    }

    @Test
    void softLimitNeverExceedsFullScale() {
        assertTrue(Math.abs(AutoGain.softLimit(5f)) <= 1f);
        assertEquals(0.5f, AutoGain.softLimit(0.5f));
    }
}
