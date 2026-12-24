package com.voicemodulator.service;

import com.voicemodulator.VoiceModulatorCore;
import com.voicemodulator.testutil.FakeAudioDevices;
import com.voicemodulator.testutil.FakeSoundPlayer;
import com.voicemodulator.testutil.FakeVoiceEngine;
import com.voicemodulator.testutil.FakeVoiceRecorder;
import com.voicemodulator.testutil.TestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

/** Full core on a throwaway database with fake audio components. */
abstract class ServiceTestBase {

    @TempDir
    Path dir;

    VoiceModulatorCore core;
    FakeVoiceEngine engine;
    FakeSoundPlayer player;
    FakeVoiceRecorder recorder;
    ProfileService profiles;
    VoiceCatalogService catalog;
    SoundboardService soundboard;
    AudioService audio;
    VoiceCheckService voiceCheck;
    /** Id of the bootstrap "Default" profile (active after start). */
    long defaultId;

    @BeforeEach
    void startCore() {
        engine = new FakeVoiceEngine();
        player = new FakeSoundPlayer();
        recorder = new FakeVoiceRecorder();
        core = VoiceModulatorCore.create(TestSupport.config(dir), new FakeAudioDevices(), engine, player, recorder);
        profiles = core.profiles();
        catalog = core.voiceCatalog();
        soundboard = core.soundboard();
        audio = core.audio();
        voiceCheck = core.voiceCheck();
        defaultId = profiles.getActiveProfile().getId();
    }

    @AfterEach
    void closeCore() {
        core.close();
    }

    Path wav(String name) {
        return TestSupport.writeWav(dir.resolve(name), 44_100f, 440, 0.1);
    }
}
