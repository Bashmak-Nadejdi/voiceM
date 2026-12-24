package com.voicemodulator.testutil;

import com.voicemodulator.config.AppConfig;
import com.voicemodulator.repository.Database;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Properties;

/** Shared helpers for tests: throwaway databases, generated WAV files, signal analysis. */
public final class TestSupport {

    private TestSupport() {
    }

    /** Config pointing at a fresh SQLite file inside {@code dir} (use a JUnit @TempDir). */
    public static AppConfig config(Path dir) {
        return config(dir, true);
    }

    public static AppConfig config(Path dir, boolean seedPresets) {
        Properties p = new Properties();
        p.setProperty(AppConfig.KEY_DB_URL, "jdbc:sqlite:" + dir.resolve("test.db"));
        p.setProperty(AppConfig.KEY_DB_SEED, String.valueOf(seedPresets));
        return AppConfig.of(p);
    }

    public static Database openDatabase(Path dir) {
        return Database.open(config(dir));
    }

    /** Writes a mono 16-bit sine-wave WAV file. */
    public static Path writeWav(Path file, float sampleRate, double hz, double seconds) {
        int n = (int) (sampleRate * seconds);
        byte[] data = new byte[n * 2];
        for (int i = 0; i < n; i++) {
            short s = (short) (Math.sin(2 * Math.PI * hz * i / sampleRate) * 0.5 * Short.MAX_VALUE);
            data[2 * i] = (byte) s;
            data[2 * i + 1] = (byte) (s >> 8);
        }
        AudioFormat format = new AudioFormat(sampleRate, 16, 1, true, false);
        try (AudioInputStream in = new AudioInputStream(new ByteArrayInputStream(data), format, n)) {
            AudioSystem.write(in, AudioFileFormat.Type.WAVE, file.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return file;
    }

    public static float[] sine(float sampleRate, double hz, int samples, double amplitude) {
        float[] s = new float[samples];
        for (int i = 0; i < samples; i++) {
            s[i] = (float) (amplitude * Math.sin(2 * Math.PI * hz * i / sampleRate));
        }
        return s;
    }

    /** Frequency (1 Hz resolution) of the strongest DFT bin in [lo, hi], ignoring samples before {@code from}. */
    public static double peakFrequency(float[] s, float sampleRate, int from, double lo, double hi) {
        double best = 0;
        double bestF = 0;
        for (double f = lo; f <= hi; f += 1) {
            double re = 0;
            double im = 0;
            double w = 2 * Math.PI * f / sampleRate;
            for (int i = from; i < s.length; i++) {
                re += s[i] * Math.cos(w * i);
                im -= s[i] * Math.sin(w * i);
            }
            double m = re * re + im * im;
            if (m > best) {
                best = m;
                bestF = f;
            }
        }
        return bestF;
    }

    public static float maxAbs(float[] s, int from, int to) {
        float m = 0;
        for (int i = from; i < to; i++) {
            m = Math.max(m, Math.abs(s[i]));
        }
        return m;
    }
}
