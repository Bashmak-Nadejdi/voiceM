package com.voicemodulator.audio;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;
import java.util.Arrays;
import java.util.function.BooleanSupplier;

/** {@link VoiceRecorder} on Java Sound: 16-bit mono PCM lines. */
public class JavaSoundRecorder implements VoiceRecorder {

    private static final Logger log = LoggerFactory.getLogger(JavaSoundRecorder.class);
    private static final int BLOCK = 1024;

    private final JavaSoundDevices devices;

    public JavaSoundRecorder(JavaSoundDevices devices) {
        this.devices = devices;
    }

    @Override
    public float[] record(String inputDevice, float sampleRate, int maxSamples, AudioLevelListener levels,
                          BooleanSupplier stop) {
        AudioFormat format = new AudioFormat(sampleRate, 16, 1, true, false);
        TargetDataLine line = devices.openInput(inputDevice, format, BLOCK * 2 * 4);
        float[] out = new float[maxSamples];
        float[] block = new float[BLOCK];
        byte[] bytes = new byte[BLOCK * 2];
        int total = 0;
        try {
            line.start();
            while (total < maxSamples && !stop.getAsBoolean()) {
                int want = Math.min(BLOCK, maxSamples - total) * 2;
                int n = line.read(bytes, 0, want);
                if (n <= 0) {
                    break;
                }
                int count = PcmConverter.toFloats(bytes, n, block);
                System.arraycopy(block, 0, out, total, count);
                total += count;
                if (levels != null) {
                    levels.onLevels(PcmConverter.peak(block, count), 0f);
                }
            }
        } finally {
            line.stop();
            line.close();
        }
        log.info("Recorded {} samples ({} s)", total, String.format(java.util.Locale.ROOT, "%.1f", total / sampleRate));
        return total == maxSamples ? out : Arrays.copyOf(out, total);
    }

    @Override
    public PlaybackHandle play(float[] samples, float sampleRate, double volume, String outputDevice) {
        AudioFormat format = new AudioFormat(sampleRate, 16, 1, true, false);
        byte[] pcm = new byte[samples.length * 2];
        float[] scaled = AutoGain.normalize(samples); // mic recordings are usually far too quiet
        for (int i = 0; i < scaled.length; i++) {
            scaled[i] = (float) (scaled[i] * volume);
        }
        PcmConverter.toBytes(scaled, scaled.length, pcm);

        // open synchronously so device errors reach the caller
        SourceDataLine line = devices.openOutput(outputDevice, format, (int) (sampleRate / 5) * 2); // ~200 ms
        PlaybackHandle handle = new PlaybackHandle("voice check", () -> {
            line.stop();
            line.flush();
        });
        Thread t = new Thread(() -> {
            Throwable failure = null;
            try {
                line.start();
                for (int off = 0; off < pcm.length && !handle.isStopRequested(); off += BLOCK * 2) {
                    line.write(pcm, off, Math.min(BLOCK * 2, pcm.length - off));
                }
                if (!handle.isStopRequested()) {
                    line.drain();
                }
            } catch (RuntimeException e) {
                failure = e;
                log.warn("Clip playback failed: {}", e.toString());
            } finally {
                line.stop();
                line.close();
                if (failure == null) {
                    handle.markCompleted();
                } else {
                    handle.markFailed(failure);
                }
            }
        }, "voice-check-playback");
        t.setDaemon(true);
        t.start();
        return handle;
    }
}
