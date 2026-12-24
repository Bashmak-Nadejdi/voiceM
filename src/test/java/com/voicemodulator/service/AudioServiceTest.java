package com.voicemodulator.service;

import com.voicemodulator.audio.dsp.EffectChain;
import com.voicemodulator.exception.OperationNotAllowedException;
import com.voicemodulator.model.AppSettings;
import com.voicemodulator.model.SoundboardItem;
import com.voicemodulator.model.UserProfile;
import com.voicemodulator.model.VoiceCategory;
import com.voicemodulator.model.VoicePreset;
import com.voicemodulator.testutil.FakeSoundPlayer.Play;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Service ↔ audio wiring, verified against fake engine/player (no sound hardware needed). */
class AudioServiceTest extends ServiceTestBase {

    private VoicePreset builtIn(String name) {
        return catalog.search(defaultId, name, null, false).stream()
                .filter(p -> p.getName().equals(name)).findFirst().orElseThrow();
    }

    private boolean chainIsEmpty() {
        return engine.effect instanceof EffectChain c && c.isEmpty();
    }

    @Test
    void listsDevices() {
        assertEquals(1, audio.listInputDevices().size());
        assertEquals(2, audio.listOutputDevices().size());
    }

    @Test
    void startUsesActiveProfileSettingsAndPreset() {
        AppSettings s = profiles.getSettings(defaultId);
        s.setInputDeviceName("Fake Mic");
        s.setSampleRate(48_000f);
        s.setBufferSize(512);
        profiles.updateSettings(s);
        catalog.selectActivePreset(defaultId, builtIn("Пират").getId());

        audio.startVoiceChanger();

        assertTrue(audio.isVoiceChangerRunning());
        assertEquals("Fake Mic", engine.config.inputDevice());
        assertEquals(48_000f, engine.config.sampleRate());
        assertEquals(512, engine.config.bufferFrames());
        assertTrue(audio.currentEffectDescription().startsWith("pitch(-4.0 st)"), audio.currentEffectDescription());

        audio.stopVoiceChanger();
        assertFalse(audio.isVoiceChangerRunning());
    }

    @Test
    void presetChangesAreHotSwappedWithoutRestart() {
        audio.startVoiceChanger();
        assertTrue(chainIsEmpty(), "no preset selected = clean voice");

        audio.selectPreset(builtIn("Гелиевый робот").getId());
        assertTrue(engine.effect.name().contains("delay(4 ms"), engine.effect.name());

        VoicePreset mine = catalog.duplicatePreset(defaultId, builtIn("Гелиевый робот").getId(), "Mine");
        audio.selectPreset(mine.getId());
        catalog.updateCustomPreset(defaultId, mine.getId(), new VoicePreset("Mine", VoiceCategory.CUSTOM).withPitch(7).withFormant(7));
        assertEquals("pitch(+7.0 st)", engine.effect.name(), "editing the active preset updates the chain live");

        catalog.deleteCustomPreset(defaultId, mine.getId());
        assertTrue(chainIsEmpty(), "deleting the active preset falls back to clean voice");
        assertEquals(1, engine.starts, "none of this reopened the devices");
    }

    @Test
    void presetChangesOfInactiveProfileAreIgnored() {
        UserProfile other = profiles.createProfile("Other");
        audio.startVoiceChanger();
        catalog.selectActivePreset(other.getId(), builtIn("Гелиевый робот").getId());
        assertTrue(chainIsEmpty());
    }

    @Test
    void runtimeSettingsApplyLiveAndDeviceSettingsRestart() {
        audio.startVoiceChanger();

        audio.setVoiceChangerEnabled(false);
        assertTrue(engine.bypass);
        assertFalse(profiles.getSettings(defaultId).isVoiceChangerEnabled(), "choice is persisted");

        AppSettings s = profiles.getSettings(defaultId);
        s.setMasterVolume(0.5);
        profiles.updateSettings(s);
        assertEquals(0.5, engine.outputVolume);
        assertEquals(1, engine.starts);

        s.setOutputDeviceName("CABLE Input");
        profiles.updateSettings(s);
        assertEquals(2, engine.starts);
        assertEquals("CABLE Input", engine.config.outputDevice());
        assertTrue(engine.config.bypass(), "restart keeps bypass state");
    }

    @Test
    void switchingProfileRestartsRunningEngineAndStopsSounds() {
        UserProfile other = profiles.createProfile("Other");
        profiles.switchProfile(other.getId());
        assertEquals(0, engine.starts, "not running: nothing to restart");

        profiles.switchProfile(defaultId);
        audio.startVoiceChanger();
        profiles.switchProfile(other.getId());
        assertEquals(2, engine.starts);
        assertTrue(player.stopAllCalls >= 2);
    }

    @Test
    void playSoundComputesVolumeRecordsPlayAndHonorsMonitor() {
        SoundboardItem item = soundboard.addSound(defaultId, "Horn", wav("horn.wav").toString(), "F5", 0.8);
        AppSettings s = profiles.getSettings(defaultId);
        s.setSoundboardVolume(0.5);
        s.setMasterVolume(0.5);
        profiles.updateSettings(s);

        audio.playSound(item.getId());
        Play p = player.plays.get(0);
        assertEquals(0.2, p.volume(), 1e-9);
        assertNull(p.device());
        assertEquals(1, soundboard.getSound(item.getId()).getPlayCount());

        s.setOutputDeviceName("CABLE Input");
        s.setMonitorEnabled(true);
        profiles.updateSettings(s);
        player.plays.clear();
        assertTrue(audio.playSoundByHotkey("f5").isPresent());
        assertEquals(List.of("CABLE Input", "null"), player.plays.stream().map(x -> String.valueOf(x.device())).toList());
        assertEquals(2, soundboard.getSound(item.getId()).getPlayCount());
    }

    @Test
    void monitorFailureDoesNotBreakMainPlayback() {
        SoundboardItem item = soundboard.addSound(defaultId, "Horn", wav("horn.wav").toString(), null, 1);
        AppSettings s = profiles.getSettings(defaultId);
        s.setOutputDeviceName("CABLE Input");
        s.setMonitorEnabled(true);
        profiles.updateSettings(s);
        player.failingDevice = "null";

        audio.playSound(item.getId());
        assertEquals(1, player.plays.size());
        assertEquals("CABLE Input", player.plays.get(0).device());
    }

    @Test
    void cannotPlayOtherProfilesSoundAndUnboundHotkeyIsEmpty() {
        SoundboardItem item = soundboard.addSound(defaultId, "Horn", wav("horn.wav").toString(), null, 1);
        UserProfile other = profiles.createProfile("Other");
        profiles.switchProfile(other.getId());

        assertThrows(OperationNotAllowedException.class, () -> audio.playSound(item.getId()));
        assertTrue(audio.playSoundByHotkey("F12").isEmpty());
        assertEquals(0, soundboard.getSound(item.getId()).getPlayCount());
    }

    @Test
    void closeReleasesAudio() {
        audio.startVoiceChanger();
        core.close();
        assertFalse(engine.running);
        assertTrue(player.closed);
    }

    // ---- Discord mode ----

    @Test
    void recognizesVirtualCableNames() {
        assertTrue(AudioService.isVirtualCable("CABLE Input (VB-Audio Virtual Cable)"));
        assertTrue(AudioService.isVirtualCable("CABLE Input"));
        assertTrue(AudioService.isVirtualCable("CABLE-A Input (VB-Audio Cable A)"));
        assertFalse(AudioService.isVirtualCable("CABLE Output (VB-Audio Virtual Cable)"));
        assertFalse(AudioService.isVirtualCable("Speakers (Realtek High Definition Audio)"));
        assertFalse(AudioService.isVirtualCable(null));
    }

    @Test
    void discordModeSendsVoiceToCableAndKeepsMonitoring() {
        assertFalse(audio.isDiscordModeOn());

        assertEquals("CABLE Input", audio.enableDiscordMode().orElseThrow().name());

        assertTrue(audio.isDiscordModeOn());
        assertTrue(audio.isVoiceChangerRunning());
        assertEquals("CABLE Input", engine.config.outputDevice());
        assertTrue(engine.config.monitor());
        AppSettings s = profiles.getSettings(defaultId);
        assertEquals("CABLE Input", s.getOutputDeviceName());
        assertTrue(s.isMonitorEnabled());

        audio.disableDiscordMode();

        assertFalse(audio.isDiscordModeOn());
        assertTrue(audio.isVoiceChangerRunning(), "turning the mode off leaves the voice on");
        assertNull(engine.config.outputDevice());
        assertFalse(engine.config.monitor());
    }

    @Test
    void discordModeWithoutCableChangesNothing() {
        com.voicemodulator.audio.AudioDevices noCable = new com.voicemodulator.audio.AudioDevices() {
            @Override
            public List<com.voicemodulator.audio.AudioDeviceInfo> listInputDevices() {
                return List.of();
            }

            @Override
            public List<com.voicemodulator.audio.AudioDeviceInfo> listOutputDevices() {
                return List.of(new com.voicemodulator.audio.AudioDeviceInfo("Speakers", "", "test",
                        com.voicemodulator.audio.AudioDeviceInfo.Direction.OUTPUT));
            }
        };
        com.voicemodulator.testutil.FakeVoiceEngine otherEngine = new com.voicemodulator.testutil.FakeVoiceEngine();
        try (com.voicemodulator.VoiceModulatorCore other = com.voicemodulator.VoiceModulatorCore.create(
                com.voicemodulator.testutil.TestSupport.config(dir.resolve("no-cable")), noCable, otherEngine,
                new com.voicemodulator.testutil.FakeSoundPlayer(), new com.voicemodulator.testutil.FakeVoiceRecorder())) {
            assertTrue(other.audio().enableDiscordMode().isEmpty());
            assertFalse(other.audio().isDiscordModeOn());
            assertFalse(otherEngine.running);
            AppSettings s = other.profiles().getActiveSettings();
            assertNull(s.getOutputDeviceName());
            assertFalse(s.isMonitorEnabled());
        }
    }
}
