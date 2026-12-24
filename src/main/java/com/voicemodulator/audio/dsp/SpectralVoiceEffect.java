package com.voicemodulator.audio.dsp;

import java.util.Arrays;
import java.util.Locale;
import java.util.Random;

/**
 * Changes the character of a voice in the frequency domain (STFT, 75 % overlap):
 * <ul>
 *   <li><b>formant shift</b>: moves the spectral envelope (the resonances of the throat and mouth,
 *       i.e. the "size of the head") without touching the pitch. Up sounds like a child or a woman,
 *       down like a big man or a giant. The envelope comes from the cepstrum, so harmonics stay put.</li>
 *   <li><b>whisper</b>: random phases turn the voiced sound into breath.</li>
 *   <li><b>robot</b>: equal phases in every frame make a flat buzzing machine voice at
 *       {@code sampleRate / hop} Hz, whatever the speaker's own pitch.</li>
 * </ul>
 * Latency: one frame (~23 ms at 44.1 kHz).
 */
public final class SpectralVoiceEffect implements AudioEffect {

    /** Cepstral lifter: quefrencies below ~1 ms describe the envelope, above it the pitch. */
    private static final double LIFTER_SECONDS = 0.0011;
    private static final double MAX_ENVELOPE_GAIN = Math.log(12.0);

    private final double formantRatio;
    private final double whisper;
    private final double robot;

    private final int n;
    private final int hop;
    private final int latency;
    private final Fft fft;
    private final double[] window;
    private final int lifter;
    private final float[] inFifo;
    private final float[] outFifo;
    private final double[] accum;
    private final double[] re;
    private final double[] im;
    private final double[] cre;
    private final double[] cim;
    private final double[] envelope;
    private final Random random = new Random();
    private int rover;

    /**
     * @param formantRatio envelope stretch: 1 = unchanged, 2 = one octave up, 0.5 = one octave down
     */
    public SpectralVoiceEffect(double formantRatio, double whisper, double robot, float sampleRate) {
        this.formantRatio = formantRatio;
        this.whisper = clamp01(whisper);
        this.robot = clamp01(robot);
        this.n = sampleRate > 32_000 ? 1024 : 512;
        this.hop = n / 4;
        this.latency = n - hop;
        this.fft = new Fft(n);
        this.window = new double[n];
        for (int i = 0; i < n; i++) {
            window[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / n); // periodic Hann
        }
        this.lifter = Math.max(8, (int) Math.round(sampleRate * LIFTER_SECONDS));
        inFifo = new float[n];
        outFifo = new float[hop];
        accum = new double[n];
        re = new double[n];
        im = new double[n];
        cre = new double[n];
        cim = new double[n];
        envelope = new double[n / 2 + 1];
        reset();
    }

    /** Ratio from a formant shift in semitones. */
    public static double ratioOf(double semitones) {
        return Math.pow(2.0, semitones / 12.0);
    }

    @Override
    public void process(float[] samples, int offset, int length) {
        for (int i = offset, end = offset + length; i < end; i++) {
            inFifo[rover] = samples[i];
            samples[i] = outFifo[rover - latency];
            if (++rover >= n) {
                rover = latency;
                processFrame();
            }
        }
    }

    private void processFrame() {
        for (int i = 0; i < n; i++) {
            re[i] = inFifo[i] * window[i];
            im[i] = 0.0;
        }
        fft.forward(re, im);

        int half = n / 2;
        boolean shiftFormants = Math.abs(formantRatio - 1.0) > 1e-3;
        if (shiftFormants) {
            computeEnvelope(half);
        }
        double keep = Math.max(0.0, 1.0 - whisper - robot);
        for (int k = 0; k <= half; k++) {
            double mag = Math.hypot(re[k], im[k]);
            double scale = 1.0;
            if (shiftFormants) {
                double src = k / formantRatio;
                double target = src >= half ? envelope[half] - 3.0 : interpolate(envelope, src);
                double diff = Math.max(-MAX_ENVELOPE_GAIN, Math.min(MAX_ENVELOPE_GAIN, target - envelope[k]));
                scale = Math.exp(diff);
            }
            double r = re[k] * scale * keep;
            double m = im[k] * scale * keep;
            if (whisper > 0) {
                double phase = random.nextDouble() * 2 * Math.PI;
                r += mag * scale * whisper * Math.cos(phase);
                m += mag * scale * whisper * Math.sin(phase);
            }
            if (robot > 0) {
                // the same phase in every frame (pulse in the middle of the frame) = buzz at sampleRate / hop
                r += mag * scale * robot * ((k & 1) == 0 ? 1 : -1);
            }
            re[k] = r;
            im[k] = m;
        }
        im[0] = 0;
        im[half] = 0;
        for (int k = 1; k < half; k++) {
            re[n - k] = re[k];
            im[n - k] = -im[k];
        }
        fft.inverse(re, im);

        // windowed overlap-add; Hann² at 75 % overlap sums to 1.5
        for (int i = 0; i < n; i++) {
            accum[i] += re[i] * window[i] / 1.5;
        }
        for (int i = 0; i < hop; i++) {
            outFifo[i] = (float) accum[i];
        }
        System.arraycopy(accum, hop, accum, 0, n - hop);
        Arrays.fill(accum, n - hop, n, 0.0);
        System.arraycopy(inFifo, hop, inFifo, 0, latency);
    }

    /** Smooth log-magnitude envelope via a liftered real cepstrum. */
    private void computeEnvelope(int half) {
        for (int k = 0; k <= half; k++) {
            double lm = Math.log(Math.hypot(re[k], im[k]) + 1e-7);
            cre[k] = lm;
            if (k > 0 && k < half) {
                cre[n - k] = lm;
            }
        }
        Arrays.fill(cim, 0.0);
        fft.inverse(cre, cim);
        for (int q = lifter + 1; q < n - lifter; q++) {
            cre[q] = 0.0;
        }
        Arrays.fill(cim, 0.0);
        fft.forward(cre, cim);
        System.arraycopy(cre, 0, envelope, 0, half + 1);
    }

    private static double interpolate(double[] a, double x) {
        int i = (int) x;
        double f = x - i;
        return a[i] + (a[Math.min(i + 1, a.length - 1)] - a[i]) * f;
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    @Override
    public void reset() {
        Arrays.fill(inFifo, 0f);
        Arrays.fill(outFifo, 0f);
        Arrays.fill(accum, 0.0);
        rover = latency;
        random.setSeed(0x5EED);
    }

    @Override
    public String name() {
        StringBuilder sb = new StringBuilder("voice(");
        if (Math.abs(formantRatio - 1.0) > 1e-3) {
            sb.append(String.format(Locale.ROOT, "formant ×%.2f", formantRatio));
        }
        if (whisper > 0) {
            sb.append(sb.length() > 6 ? ", " : "").append(String.format(Locale.ROOT, "whisper %.2f", whisper));
        }
        if (robot > 0) {
            sb.append(sb.length() > 6 ? ", " : "").append(String.format(Locale.ROOT, "robot %.2f", robot));
        }
        return sb.append(')').toString();
    }
}
