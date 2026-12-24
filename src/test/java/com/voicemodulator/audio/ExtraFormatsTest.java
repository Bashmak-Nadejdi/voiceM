package com.voicemodulator.audio;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import javax.sound.sampled.AudioInputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Decodes real MP3 / Ogg / FLAC files through the soundboard path when a sample folder is given:
 * {@code mvn test -Daudio.samples=C:/path/to/folder} (files named sample.mp3, sample.ogg, sample.flac).
 */
class ExtraFormatsTest {

    private static Path sample(String ext) {
        String dir = System.getProperty("audio.samples");
        Assumptions.assumeTrue(dir != null && !dir.isBlank(), "audio.samples not set");
        Path p = Path.of(dir, "sample." + ext);
        Assumptions.assumeTrue(Files.isRegularFile(p), "no " + p);
        return p;
    }

    private static void decodes(String ext) throws Exception {
        Path file = sample(ext);
        JavaSoundPlayer.probe(file);
        try (AudioInputStream pcm = JavaSoundPlayer.openAsPcm16(file)) {
            assertEquals(16, pcm.getFormat().getSampleSizeInBits());
            byte[] buf = new byte[1 << 16];
            long total = 0;
            int n;
            boolean nonSilent = false;
            while ((n = pcm.read(buf)) >= 0) {
                total += n;
                for (int i = 0; i + 1 < n && !nonSilent; i += 2) {
                    nonSilent = Math.abs((short) ((buf[i] & 0xFF) | (buf[i + 1] << 8))) > 64;
                }
            }
            assertTrue(total > 10_000, ext + " decoded only " + total + " bytes");
            assertTrue(nonSilent, ext + " decoded to silence");
        }
    }

    @Test void mp3() throws Exception { decodes("mp3"); }
    @Test void ogg() throws Exception { decodes("ogg"); }
    @Test void flac() throws Exception { decodes("flac"); }
}
