package com.voicemodulator.audio;

import com.voicemodulator.exception.AudioException;
import com.voicemodulator.model.AppSettings;
import com.voicemodulator.testutil.TestSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Hardware-independent parts of the audio core. */
class AudioCoreTest {

    @TempDir
    Path dir;

    @Test
    void pcmRoundTripAndClipping() {
        float[] in = {0f, 0.5f, -0.5f, 0.999f, -1f, 1.7f, -3f};
        byte[] bytes = new byte[in.length * 2];
        PcmConverter.toBytes(in, in.length, bytes);
        float[] out = new float[in.length];
        assertEquals(in.length, PcmConverter.toFloats(bytes, bytes.length, out));

        for (int i = 0; i < 5; i++) {
            assertEquals(in[i], out[i], 1.0 / 32768 + 1e-6, "sample " + i);
        }
        assertEquals(32767 / 32768f, out[5], 1e-6, "positive overflow clips");
        assertEquals(-1f, out[6], 1e-6, "negative overflow clips");
        assertEquals(1f, PcmConverter.peak(out, 7), 1e-6);
    }

    @Test
    void scale16AppliesGainWithClipping() {
        float[] in = {0.5f, -0.5f};
        byte[] bytes = new byte[4];
        PcmConverter.toBytes(in, 2, bytes);
        byte[] copy = bytes.clone();
        PcmConverter.scale16(copy, 4, 1.0);
        assertArrayEquals(bytes, copy, "gain 1 is a no-op");

        PcmConverter.scale16(bytes, 4, 4.0);
        float[] out = new float[2];
        PcmConverter.toFloats(bytes, 4, out);
        assertEquals(32767 / 32768f, out[0], 1e-6);
        assertEquals(-1f, out[1], 1e-6);
    }

    @Test
    void engineConfigFromSettingsAndRestartRules() {
        AppSettings s = AppSettings.defaultsFor(1L);
        s.setVoiceChangerEnabled(false);
        s.setMasterVolume(0.4);
        VoiceEngineConfig a = VoiceEngineConfig.from(s);
        assertTrue(a.bypass());
        assertEquals(0.4, a.outputVolume());

        s.setMasterVolume(0.9);
        s.setVoiceChangerEnabled(true);
        assertFalse(a.requiresRestart(VoiceEngineConfig.from(s)), "volume/bypass are live controls");
        s.setOutputDeviceName("CABLE Input");
        assertTrue(a.requiresRestart(VoiceEngineConfig.from(s)));
        s.setOutputDeviceName(null);
        s.setBufferSize(512);
        assertTrue(a.requiresRestart(VoiceEngineConfig.from(s)));
    }

    @Test
    void playbackHandleStopIsIdempotentAndCombineWaitsForAll() {
        AtomicInteger stops = new AtomicInteger();
        PlaybackHandle a = new PlaybackHandle("a", stops::incrementAndGet);
        PlaybackHandle b = new PlaybackHandle("b", stops::incrementAndGet);
        PlaybackHandle both = PlaybackHandle.combine("both", a, b);

        assertTrue(both.isPlaying());
        both.stop();
        both.stop();
        a.stop();
        assertEquals(2, stops.get(), "each underlying stop action runs once");

        a.markCompleted();
        assertTrue(both.isPlaying(), "still waiting for b");
        b.markCompleted();
        assertTrue(both.await(Duration.ofSeconds(1)));
        assertFalse(both.isPlaying());
        assertFalse(PlaybackHandle.completed("x").isPlaying());
    }

    @Test
    void decodesAndConvertsWavToPcm16() throws Exception {
        Path wav = TestSupport.writeWav(dir.resolve("t.wav"), 22_050f, 440, 0.25);
        try (AudioInputStream pcm = JavaSoundPlayer.openAsPcm16(wav)) {
            AudioFormat f = pcm.getFormat();
            assertEquals(AudioFormat.Encoding.PCM_SIGNED, f.getEncoding());
            assertEquals(16, f.getSampleSizeInBits());
            assertEquals(22_050f, f.getSampleRate());
            assertFalse(f.isBigEndian());
        }
    }

    @Test
    void undecodableFilesFailWithAudioException() throws Exception {
        Path garbage = Files.writeString(dir.resolve("fake.wav"), "this is not a wav file");
        assertThrows(AudioException.class, () -> JavaSoundPlayer.openAsPcm16(garbage));
        try (JavaSoundPlayer player = new JavaSoundPlayer(new JavaSoundDevices())) {
            assertThrows(AudioException.class, () -> player.play(dir.resolve("missing.wav"), 1, null));
            assertEquals(0, player.activeCount());
        }
    }
}
