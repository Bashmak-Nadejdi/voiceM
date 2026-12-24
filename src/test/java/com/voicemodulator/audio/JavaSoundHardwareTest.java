package com.voicemodulator.audio;

import com.voicemodulator.audio.dsp.PitchShiftEffect;
import com.voicemodulator.exception.AudioException;
import com.voicemodulator.testutil.TestSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/**
 * Tests against real sound devices.
 * Device listing always runs (it is silent and works on headless machines too).
 * Tests that make sound or open the microphone are opt-in:
 * {@code mvn test -Daudio.hardware=true}.
 */
class JavaSoundHardwareTest {

    @TempDir
    Path dir;

    private final JavaSoundDevices devices = new JavaSoundDevices();

    @Test
    void listingDevicesNeverFails() {
        List<AudioDeviceInfo> in = assertDoesNotThrow(devices::listInputDevices);
        List<AudioDeviceInfo> out = assertDoesNotThrow(devices::listOutputDevices);
        in.forEach(d -> assertTrue(d.direction() == AudioDeviceInfo.Direction.INPUT));
        out.forEach(d -> assertTrue(d.direction() == AudioDeviceInfo.Direction.OUTPUT));
        assertTrue(devices.findMixer("definitely not a device", AudioDeviceInfo.Direction.OUTPUT).isEmpty());
    }

    @Test
    @EnabledIfSystemProperty(named = "audio.hardware", matches = "true")
    void playsAndStopsSoundsOnDefaultOutput() {
        assumeFalse(devices.listOutputDevices().isEmpty(), "no output device");
        Path tone = TestSupport.writeWav(dir.resolve("tone.wav"), 22_050f, 523, 0.2);
        try (JavaSoundPlayer player = new JavaSoundPlayer(devices)) {
            PlaybackHandle h = player.play(tone, 0.05, null);
            assertTrue(h.await(Duration.ofSeconds(5)));
            assertFalse(h.completion().isCompletedExceptionally());

            PlaybackHandle stopped = player.play(tone, 0.05, null);
            stopped.stop();
            assertTrue(stopped.await(Duration.ofSeconds(2)));

            PlaybackHandle fallback = player.play(tone, 0.05, "No Such Device");
            assertTrue(fallback.await(Duration.ofSeconds(5)), "missing device falls back to default");
        }
    }

    @Test
    @EnabledIfSystemProperty(named = "audio.hardware", matches = "true")
    void voiceEngineProcessesMicrophoneInRealTime() throws Exception {
        assumeFalse(devices.listInputDevices().isEmpty(), "no input device");
        JavaSoundVoiceEngine engine = new JavaSoundVoiceEngine(devices);
        AtomicInteger blocks = new AtomicInteger();
        engine.setLevelListener((inPeak, outPeak) -> blocks.incrementAndGet());
        engine.setEffect(new PitchShiftEffect(5, 44_100f));
        try {
            // output volume 0: no audible feedback loop between speakers and microphone
            engine.start(new VoiceEngineConfig(null, null, false, 44_100f, 1024, false, 0.0));
            Thread.sleep(1000);
            assertTrue(engine.isRunning());
            assertTrue(blocks.get() >= 30, "expected ~43 blocks/s, got " + blocks.get());
        } catch (AudioException e) {
            org.junit.jupiter.api.Assumptions.abort("microphone unavailable: " + e.getMessage());
        } finally {
            engine.stop();
        }
        assertFalse(engine.isRunning());
    }
}
