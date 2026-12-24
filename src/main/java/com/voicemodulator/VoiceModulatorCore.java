package com.voicemodulator;

import com.voicemodulator.audio.AudioDevices;
import com.voicemodulator.audio.JavaSoundDevices;
import com.voicemodulator.audio.JavaSoundPlayer;
import com.voicemodulator.audio.JavaSoundRecorder;
import com.voicemodulator.audio.JavaSoundVoiceEngine;
import com.voicemodulator.audio.SoundPlayer;
import com.voicemodulator.audio.VoiceEngine;
import com.voicemodulator.audio.VoiceRecorder;
import com.voicemodulator.audio.dsp.PresetEffectMapper;
import com.voicemodulator.config.AppConfig;
import com.voicemodulator.report.ReportService;
import com.voicemodulator.report.SoundUsageRepository;
import com.voicemodulator.repository.Database;
import com.voicemodulator.repository.db.JdbcHelper;
import com.voicemodulator.security.FieldCipher;
import com.voicemodulator.service.AppEvents;
import com.voicemodulator.service.AudioService;
import com.voicemodulator.service.ProfileService;
import com.voicemodulator.service.SoundboardService;
import com.voicemodulator.service.VoiceCheckService;
import com.voicemodulator.service.VoiceCatalogService;

/**
 * Composition root: wires database, services and audio together.
 * The JavaFX UI starts it after login; the console runner uses it without an account.
 * <pre>{@code
 * try (VoiceModulatorCore core = VoiceModulatorCore.start(AppConfig.load())) {
 *     core.audio().startVoiceChanger();
 * }
 * }</pre>
 */
public final class VoiceModulatorCore implements AutoCloseable {

    private final Database database;
    private final AppEvents events;
    private final ProfileService profiles;
    private final VoiceCatalogService voiceCatalog;
    private final SoundboardService soundboard;
    private final AudioService audio;
    private final VoiceCheckService voiceCheck;
    private final ReportService reports;

    private VoiceModulatorCore(AppConfig config, FieldCipher cipher, AudioDevices devices, VoiceEngine engine, SoundPlayer player,
                               VoiceRecorder recorder) {
        this.database = Database.open(config, cipher);
        this.events = new AppEvents();
        this.profiles = new ProfileService(database.profiles(), database.settings(), database.soundboard(),
                database.connections(), events);
        this.voiceCatalog = new VoiceCatalogService(database.presets(), database.profiles(),
                database.connections(), events);
        this.soundboard = new SoundboardService(database.soundboard(), database.profiles(), database.settings(),
                database.connections());
        this.reports = new ReportService(new SoundUsageRepository(new JdbcHelper(database.connections())));
        PresetEffectMapper effects = PresetEffectMapper.withDefaults();
        this.audio = new AudioService(profiles, voiceCatalog, soundboard, devices, engine, player, effects);
        this.voiceCheck = new VoiceCheckService(profiles, voiceCatalog, audio, recorder, effects);
        events.addListener(audio);
        profiles.ensureActiveProfile();
    }

    /** Java Sound wiring for a database without an account (console smoke test). */
    public static VoiceModulatorCore start(AppConfig config) {
        return start(config, FieldCipher.NONE);
    }

    /** Production wiring: started after login with the cipher of the session. */
    public static VoiceModulatorCore start(AppConfig config, FieldCipher cipher) {
        JavaSoundDevices devices = new JavaSoundDevices();
        return new VoiceModulatorCore(config, cipher, devices, new JavaSoundVoiceEngine(devices), new JavaSoundPlayer(devices),
                new JavaSoundRecorder(devices));
    }

    /** Custom wiring, e.g. with fake audio components in tests. */
    public static VoiceModulatorCore create(AppConfig config, AudioDevices devices, VoiceEngine engine,
                                           SoundPlayer player) {
        return create(config, devices, engine, player, VoiceRecorder.unsupported());
    }

    /** Custom wiring including the voice-check recorder. */
    public static VoiceModulatorCore create(AppConfig config, AudioDevices devices, VoiceEngine engine,
                                           SoundPlayer player, VoiceRecorder recorder) {
        return new VoiceModulatorCore(config, FieldCipher.NONE, devices, engine, player, recorder);
    }

    public Database database() {
        return database;
    }

    public AppEvents events() {
        return events;
    }

    public ProfileService profiles() {
        return profiles;
    }

    public VoiceCatalogService voiceCatalog() {
        return voiceCatalog;
    }

    public SoundboardService soundboard() {
        return soundboard;
    }

    public AudioService audio() {
        return audio;
    }

    public VoiceCheckService voiceCheck() {
        return voiceCheck;
    }

    public ReportService reports() {
        return reports;
    }

    @Override
    public void close() {
        voiceCheck.stopPlayback();
        audio.close();
    }
}
