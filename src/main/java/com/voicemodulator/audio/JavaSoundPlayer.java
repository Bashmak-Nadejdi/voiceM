package com.voicemodulator.audio;

import com.voicemodulator.exception.AudioException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.UnsupportedAudioFileException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * {@link SoundPlayer} on the Java Sound API. Each sound gets its own output
 * line and streaming thread; the OS mixer combines overlapping sounds.
 * Files are converted to 16-bit signed PCM (keeping rate and channels) and
 * volume is applied in software, since gain controls are not available on every line.
 */
public class JavaSoundPlayer implements SoundPlayer {

    private static final Logger log = LoggerFactory.getLogger(JavaSoundPlayer.class);

    private static final int MAX_IDLE_READS = 10_000;

    private final JavaSoundDevices devices;
    private final Set<PlaybackHandle> active = ConcurrentHashMap.newKeySet();
    private final ExecutorService executor;

    public JavaSoundPlayer(JavaSoundDevices devices) {
        this.devices = devices;
        AtomicInteger counter = new AtomicInteger();
        this.executor = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "soundboard-" + counter.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
    }

    @Override
    public PlaybackHandle play(Path file, double volume, String outputDevice) {
        if (!Files.isRegularFile(file)) {
            throw new AudioException("Sound file not found: " + file);
        }
        // Decode and open synchronously so format/device errors reach the caller.
        AudioInputStream pcm = openAsPcm16(file);
        AudioFormat format = pcm.getFormat();
        SourceDataLine line;
        try {
            int bufferBytes = Math.max(4096, (int) (format.getFrameRate() * format.getFrameSize() / 5)); // ~200 ms
            line = devices.openOutput(outputDevice, format, bufferBytes);
        } catch (AudioException e) {
            closeQuietly(pcm);
            throw e;
        }
        PlaybackHandle handle = new PlaybackHandle(file.getFileName().toString(), () -> {
            line.stop();
            line.flush();
        });
        active.add(handle);
        executor.execute(() -> stream(pcm, line, volume, handle));
        return handle;
    }

    private void stream(AudioInputStream pcm, SourceDataLine line, double volume, PlaybackHandle handle) {
        Throwable failure = null;
        try (pcm) {
            byte[] buf = new byte[pcm.getFormat().getFrameSize() * 1024];
            line.start();
            int n;
            int idle = 0;
            // some decoders (Ogg Vorbis) may return 0 bytes before data is ready; only -1 means the end
            while (!handle.isStopRequested() && (n = pcm.read(buf, 0, buf.length)) >= 0) {
                if (n == 0) {
                    if (++idle > MAX_IDLE_READS) {
                        break;
                    }
                    Thread.onSpinWait();
                    continue;
                }
                idle = 0;
                PcmConverter.scale16(buf, n, volume);
                line.write(buf, 0, n);
            }
            if (!handle.isStopRequested()) {
                line.drain();
            }
        } catch (IOException | RuntimeException e) {
            failure = e;
            log.warn("Playback of {} failed: {}", handle.label(), e.toString());
        } finally {
            line.stop();
            line.close();
            active.remove(handle);
            if (failure == null) {
                handle.markCompleted();
            } else {
                handle.markFailed(failure);
            }
        }
    }

    /**
     * Checks that the file can be decoded (e.g. before adding it to the soundboard).
     *
     * @throws AudioException with a readable reason if it cannot
     */
    public static void probe(Path file) {
        try (AudioInputStream in = openAsPcm16(file)) {
            byte[] buf = new byte[in.getFormat().getFrameSize() * 64];
            for (int i = 0, n = 0; i < 1000 && n == 0; i++) {
                n = in.read(buf);
                if (n < 0) {
                    throw new AudioException("Файл пустой или повреждён: " + file.getFileName());
                }
            }
        } catch (IOException e) {
            throw new AudioException("Не удалось прочитать звук: " + file.getFileName(), e);
        }
    }

    /** Opens any supported file (WAV/AIFF/AU, MP3, Ogg Vorbis, FLAC) as 16-bit signed little-endian PCM. */
    public static AudioInputStream openAsPcm16(Path file) {
        AudioInputStream source;
        try {
            source = AudioSystem.getAudioInputStream(file.toFile());
        } catch (UnsupportedAudioFileException e) {
            throw new AudioException("Не удалось распознать звук «" + file.getFileName()
                    + "». Подходят MP3, WAV, OGG, FLAC, AIFF, AU.", e);
        } catch (IOException e) {
            throw new AudioException("Cannot read audio file: " + file, e);
        }
        AudioFormat src = source.getFormat();
        int channels = src.getChannels() > 0 ? src.getChannels() : 2;
        AudioFormat target = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, src.getSampleRate(), 16,
                channels, channels * 2, src.getSampleRate(), false);
        if (src.matches(target)) {
            return source;
        }
        if (!AudioSystem.isConversionSupported(target, src)) {
            closeQuietly(source);
            throw new AudioException("Этот вариант формата не поддерживается (" + src.getEncoding() + "): "
                    + file.getFileName());
        }
        return AudioSystem.getAudioInputStream(target, source);
    }

    @Override
    public void stopAll() {
        for (PlaybackHandle h : active) {
            h.stop();
        }
    }

    @Override
    public int activeCount() {
        return active.size();
    }

    @Override
    public void close() {
        stopAll();
        executor.shutdown();
        try {
            if (!executor.awaitTermination(2, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private static void closeQuietly(AudioInputStream in) {
        try {
            in.close();
        } catch (IOException ignored) {
            // nothing useful to do
        }
    }
}
