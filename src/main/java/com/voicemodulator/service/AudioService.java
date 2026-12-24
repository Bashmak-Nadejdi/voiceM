package com.voicemodulator.service;

import com.voicemodulator.audio.AudioDeviceInfo;
import com.voicemodulator.audio.AudioDevices;
import com.voicemodulator.audio.AudioLevelListener;
import com.voicemodulator.audio.PlaybackHandle;
import com.voicemodulator.audio.SoundPlayer;
import com.voicemodulator.audio.VoiceEngine;
import com.voicemodulator.audio.VoiceEngineConfig;
import com.voicemodulator.audio.dsp.EffectChain;
import com.voicemodulator.audio.dsp.PresetEffectMapper;
import com.voicemodulator.exception.OperationNotAllowedException;
import com.voicemodulator.model.AppSettings;
import com.voicemodulator.model.SoundboardItem;
import com.voicemodulator.model.UserProfile;
import com.voicemodulator.model.VoicePreset;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Bridges the services and the audio core (no UI dependencies).
 * <ul>
 *   <li>starts/stops the voice changer with the active profile's settings and preset;</li>
 *   <li>listens to {@link AppEvents}: a new or edited active preset is hot-swapped into
 *       the running engine; profile or device changes reopen the devices;</li>
 *   <li>plays soundboard sounds (by id or hotkey) and records play counts.</li>
 * </ul>
 * Register it with {@link AppEvents#addListener} (done by {@code VoiceModulatorCore}).
 */
public class AudioService implements AppEventListener, AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(AudioService.class);

    private final ProfileService profiles;
    private final VoiceCatalogService catalog;
    private final SoundboardService soundboard;
    private final AudioDevices devices;
    private final VoiceEngine engine;
    private final SoundPlayer player;
    private final PresetEffectMapper effectMapper;

    public AudioService(ProfileService profiles, VoiceCatalogService catalog, SoundboardService soundboard,
                        AudioDevices devices, VoiceEngine engine, SoundPlayer player,
                        PresetEffectMapper effectMapper) {
        this.profiles = profiles;
        this.catalog = catalog;
        this.soundboard = soundboard;
        this.devices = devices;
        this.engine = engine;
        this.player = player;
        this.effectMapper = effectMapper;
    }

    // ---- devices ----

    public List<AudioDeviceInfo> listInputDevices() {
        return devices.listInputDevices();
    }

    public List<AudioDeviceInfo> listOutputDevices() {
        return devices.listOutputDevices();
    }

    // ---- Discord mode ----

    /** "CABLE Input", "CABLE-A Input", "CABLE Input (VB-Audio Virtual Cable)": VB-CABLE's playback side. */
    private static final java.util.regex.Pattern VIRTUAL_CABLE =
            java.util.regex.Pattern.compile("\\bcable(-[a-z])? input\\b");

    /** True for VB-CABLE's playback side, the device a program plays into so others can record it. */
    static boolean isVirtualCable(String deviceText) {
        return deviceText != null && VIRTUAL_CABLE.matcher(deviceText.toLowerCase(Locale.ROOT)).find();
    }

    /** VB-CABLE's "CABLE Input" among the output devices; the plain cable is preferred over the A/B ones. */
    public Optional<AudioDeviceInfo> findVirtualCable() {
        return devices.listOutputDevices().stream()
                .filter(d -> isVirtualCable(d.name()) || isVirtualCable(d.description()))
                .min(java.util.Comparator.comparingInt(d -> isPlainCable(d) ? 0 : 1));
    }

    private static boolean isPlainCable(AudioDeviceInfo d) {
        return d.name().toLowerCase(Locale.ROOT).contains("cable input");
    }

    /** Discord mode is on when the voice goes to the virtual cable and the user hears it in the headphones. */
    public boolean isDiscordModeOn() {
        AppSettings s = profiles.getActiveSettings();
        return s.isMonitorEnabled() && isVirtualCable(s.getOutputDeviceName());
    }

    /**
     * Sends the voice to VB-CABLE ("CABLE Input"), turns monitoring on so the user still hears it,
     * and starts the voice changer. Changes nothing and returns empty when no cable is installed.
     */
    public synchronized Optional<AudioDeviceInfo> enableDiscordMode() {
        Optional<AudioDeviceInfo> cable = findVirtualCable();
        if (cable.isEmpty()) {
            return cable;
        }
        AppSettings s = profiles.getActiveSettings();
        s.setOutputDeviceName(cable.get().name());
        s.setMonitorEnabled(true);
        s.setVoiceChangerEnabled(true);
        profiles.updateSettings(s); // restarts the engine on the new output if it is running
        if (!engine.isRunning()) {
            startVoiceChanger();
        }
        log.info("Discord mode on: output '{}', monitor on", cable.get().name());
        return cable;
    }

    /** Back to the default output device without monitoring. The voice changer keeps its on/off state. */
    public synchronized void disableDiscordMode() {
        AppSettings s = profiles.getActiveSettings();
        s.setOutputDeviceName(null);
        s.setMonitorEnabled(false);
        profiles.updateSettings(s);
        log.info("Discord mode off");
    }

    // ---- voice changer ----

    /** (Re)starts the voice engine for the active profile. */
    public synchronized void startVoiceChanger() {
        UserProfile profile = profiles.getActiveProfile();
        AppSettings settings = profiles.getSettings(profile.getId());
        VoicePreset preset = catalog.getActivePreset(profile.getId()).orElse(null);
        engine.setEffect(effectMapper.buildChain(preset, settings.getSampleRate()));
        engine.start(VoiceEngineConfig.from(settings));
    }

    public synchronized void stopVoiceChanger() {
        engine.stop();
    }

    public boolean isVoiceChangerRunning() {
        return engine.isRunning();
    }

    /** Turns processing on/off (bypass) and persists the choice in the active profile's settings. */
    public void setVoiceChangerEnabled(boolean enabled) {
        AppSettings s = profiles.getActiveSettings();
        s.setVoiceChangerEnabled(enabled);
        profiles.updateSettings(s); // -> onSettingsChanged applies it live
    }

    /** Selects the active profile's preset ({@code null} = clean voice); applied live if running. */
    public Optional<VoicePreset> selectPreset(Long presetId) {
        return catalog.selectActivePreset(profiles.getActiveProfile().getId(), presetId);
    }

    /** Effect chain currently in the engine — for diagnostics. */
    public String currentEffectDescription() {
        return engine.currentEffect().name();
    }

    public void setLevelListener(AudioLevelListener listener) {
        engine.setLevelListener(listener);
    }

    // ---- soundboard playback ----

    /**
     * Plays a sound of the active profile on the configured output device (and on the
     * default device too when monitoring is on), then increments its play count.
     * Effective volume = item volume × soundboard volume × master volume.
     */
    public PlaybackHandle playSound(long itemId) {
        SoundboardItem item = soundboard.getSound(itemId);
        UserProfile active = profiles.getActiveProfile();
        if (!item.getProfileId().equals(active.getId())) {
            throw new OperationNotAllowedException("Sound " + itemId + " does not belong to the active profile");
        }
        AppSettings s = profiles.getSettings(active.getId());
        double volume = item.getVolume() * s.getSoundboardVolume() * s.getMasterVolume();
        Path file = Path.of(item.getFilePath());

        PlaybackHandle main = player.play(file, volume, s.getOutputDeviceName());
        PlaybackHandle handle = main;
        if (s.isMonitorEnabled() && s.getOutputDeviceName() != null) {
            try {
                PlaybackHandle monitor = player.play(file, volume, null);
                handle = PlaybackHandle.combine(item.getName(), main, monitor);
            } catch (RuntimeException e) {
                log.warn("Monitor playback of '{}' failed, playing on the main output only: {}",
                        item.getName(), e.getMessage());
            }
        }
        soundboard.recordPlay(itemId);
        log.info("Playing '{}' (volume {})", item.getName(), String.format(Locale.ROOT, "%.2f", volume));
        return handle;
    }

    /** Plays the active profile's sound bound to the hotkey, if any. */
    public Optional<PlaybackHandle> playSoundByHotkey(String hotkey) {
        long profileId = profiles.getActiveProfile().getId();
        return soundboard.findByHotkey(profileId, hotkey).map(item -> playSound(item.getId()));
    }

    public void stopAllSounds() {
        player.stopAll();
    }

    public int playingSoundsCount() {
        return player.activeCount();
    }

    // ---- reactions to service events ----

    @Override
    public synchronized void onActivePresetChanged(long profileId, VoicePreset preset) {
        if (!engine.isRunning() || !isActiveProfile(profileId)) {
            return;
        }
        float sampleRate = engine.currentConfig().map(VoiceEngineConfig::sampleRate)
                .orElse(AppSettings.DEFAULT_SAMPLE_RATE);
        EffectChain chain = effectMapper.buildChain(preset, sampleRate);
        engine.setEffect(chain);
        log.info("Applied preset {} -> {}", preset == null ? "<none>" : preset.getName(), chain.name());
    }

    @Override
    public synchronized void onActiveProfileChanged(UserProfile profile) {
        stopAllSounds();
        if (engine.isRunning()) {
            log.info("Active profile changed to '{}', restarting voice engine", profile.getName());
            startVoiceChanger();
        }
    }

    @Override
    public synchronized void onSettingsChanged(AppSettings settings) {
        if (!engine.isRunning() || !isActiveProfile(settings.getProfileId())) {
            return;
        }
        VoiceEngineConfig next = VoiceEngineConfig.from(settings);
        boolean restart = engine.currentConfig().map(current -> current.requiresRestart(next)).orElse(true);
        if (restart) {
            log.info("Audio device settings changed, restarting voice engine");
            startVoiceChanger();
        } else {
            engine.setBypass(next.bypass());
            engine.setOutputVolume(next.outputVolume());
        }
    }

    private boolean isActiveProfile(Long profileId) {
        try {
            return profiles.getActiveProfile().getId().equals(profileId);
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    public void close() {
        player.close();
        engine.close();
    }
}
