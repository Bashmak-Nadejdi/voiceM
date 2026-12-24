package com.voicemodulator.service;

import com.voicemodulator.exception.OperationNotAllowedException;
import com.voicemodulator.exception.ValidationException;
import com.voicemodulator.model.AppSettings;
import com.voicemodulator.model.VoicePreset;
import com.voicemodulator.service.VoiceCheckService.Recording;
import com.voicemodulator.testutil.FakeVoiceRecorder.Play;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VoiceCheckServiceTest extends ServiceTestBase {

    private VoicePreset builtIn(String name) {
        return catalog.search(defaultId, name, null, false).stream()
                .filter(p -> p.getName().equals(name)).findFirst().orElseThrow();
    }

    @Test
    void recordsFromTheActiveProfilesMicrophone() {
        AppSettings s = profiles.getSettings(defaultId);
        s.setInputDeviceName("Fake Mic");
        s.setSampleRate(16_000f);
        profiles.updateSettings(s);

        Recording r = voiceCheck.record(Duration.ofSeconds(2), null, null);

        assertEquals(1, recorder.records.size());
        assertEquals("Fake Mic", recorder.records.get(0).device());
        assertEquals(16_000f, r.sampleRate());
        assertEquals(32_000, r.samples().length);
        assertEquals(Duration.ofSeconds(2), r.duration());
    }

    @Test
    void stoppedEarlyRecordingIsShorter() {
        recorder.stopAfter = 4_410;
        Recording r = voiceCheck.record(Duration.ofSeconds(5), null, () -> true);
        assertEquals(4_410, r.samples().length);
        assertEquals(Duration.ofMillis(100), r.duration());
    }

    @Test
    void rejectsRecordingWhileVoiceChangerRuns() {
        audio.startVoiceChanger();
        assertThrows(OperationNotAllowedException.class, () -> voiceCheck.record(Duration.ofSeconds(1), null, null));
        assertTrue(recorder.records.isEmpty());
    }

    @Test
    void rejectsBadDurations() {
        assertThrows(ValidationException.class, () -> voiceCheck.record(Duration.ZERO, null, null));
        assertThrows(ValidationException.class, () -> voiceCheck.record(Duration.ofMinutes(5), null, null));
    }

    @Test
    void originalPlaybackIsUnchangedAndGoesToTheDefaultDevice() {
        AppSettings s = profiles.getSettings(defaultId);
        s.setOutputDeviceName("Virtual Cable");
        s.setMasterVolume(0.5);
        profiles.updateSettings(s);
        Recording r = voiceCheck.record(Duration.ofMillis(200), null, null);

        voiceCheck.playOriginal(r);

        Play play = recorder.plays.get(0);
        assertArrayEquals(r.samples(), play.samples());
        assertNull(play.device(), "voice check must be heard on speakers/headphones, not on the virtual cable");
        assertEquals(0.5, play.volume());
    }

    @Test
    void processedPlaybackUsesTheActivePresetAndLeavesTheRecordingIntact() {
        Recording r = voiceCheck.record(Duration.ofMillis(500), null, null);
        float[] before = r.samples().clone();
        catalog.selectActivePreset(defaultId, builtIn("Гелиевый робот").getId());

        voiceCheck.playProcessed(r);

        float[] played = recorder.plays.get(0).samples();
        assertEquals(before.length, played.length);
        assertFalse(Arrays.equals(before, played), "the preset should change the sound");
        assertArrayEquals(before, r.samples(), "the recording itself must not be modified");
    }

    @Test
    void cleanVoiceProcessesToTheSameSamples() {
        Recording r = voiceCheck.record(Duration.ofMillis(200), null, null);
        catalog.selectActivePreset(defaultId, null);
        voiceCheck.playProcessed(r);
        assertArrayEquals(r.samples(), recorder.plays.get(0).samples());
    }

    @Test
    void newPlaybackStopsThePreviousOne() {
        Recording r = voiceCheck.record(Duration.ofMillis(200), null, null);
        voiceCheck.playOriginal(r);
        voiceCheck.playProcessed(r);

        assertTrue(recorder.handles.get(0).isStopRequested());
        assertFalse(recorder.handles.get(1).isStopRequested());
    }

    @Test
    void remembersTheLastRecordingAndPreviewsUnsavedPresets() {
        assertTrue(voiceCheck.lastRecording().isEmpty());
        Recording r = voiceCheck.record(Duration.ofMillis(300), null, null);
        assertEquals(r, voiceCheck.lastRecording().orElseThrow());

        VoicePreset draft = new VoicePreset("draft", com.voicemodulator.model.VoiceCategory.CUSTOM)
                .withBand(300, 3400).withBitcrush(0.3);
        voiceCheck.playWith(r, draft);

        assertFalse(Arrays.equals(r.samples(), recorder.plays.get(0).samples()));
        assertEquals(1, recorder.records.size(), "previewing does not record again");
    }
}
