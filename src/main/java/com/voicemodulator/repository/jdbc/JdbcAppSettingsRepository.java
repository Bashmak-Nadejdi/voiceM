package com.voicemodulator.repository.jdbc;

import com.voicemodulator.model.AppSettings;
import com.voicemodulator.repository.AppSettingsRepository;
import com.voicemodulator.repository.db.JdbcHelper;
import com.voicemodulator.security.FieldCipher;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Optional;

public class JdbcAppSettingsRepository implements AppSettingsRepository {

    private static final String COLUMNS = "profile_id, input_device_name, output_device_name, master_volume, "
            + "soundboard_volume, voice_changer_enabled, monitor_enabled, sample_rate, buffer_size, push_to_talk_hotkey";

    private final JdbcHelper jdbc;
    private final FieldCipher cipher;

    public JdbcAppSettingsRepository(JdbcHelper jdbc, FieldCipher cipher) {
        this.jdbc = jdbc;
        this.cipher = cipher;
    }

    private AppSettings map(ResultSet rs) throws SQLException {
        AppSettings s = new AppSettings();
        s.setProfileId(rs.getLong("profile_id"));
        s.setInputDeviceName(cipher.decrypt(rs.getString("input_device_name")));
        s.setOutputDeviceName(cipher.decrypt(rs.getString("output_device_name")));
        s.setMasterVolume(rs.getDouble("master_volume"));
        s.setSoundboardVolume(rs.getDouble("soundboard_volume"));
        s.setVoiceChangerEnabled(JdbcHelper.getBool(rs, "voice_changer_enabled"));
        s.setMonitorEnabled(JdbcHelper.getBool(rs, "monitor_enabled"));
        s.setSampleRate(rs.getFloat("sample_rate"));
        s.setBufferSize(rs.getInt("buffer_size"));
        s.setPushToTalkHotkey(rs.getString("push_to_talk_hotkey"));
        return s;
    }

    @Override
    public Optional<AppSettings> findByProfileId(long profileId) {
        return jdbc.queryOne("SELECT " + COLUMNS + " FROM app_settings WHERE profile_id = ?", this::map, profileId);
    }

    @Override
    public AppSettings save(AppSettings s) {
        Objects.requireNonNull(s.getProfileId(), "AppSettings.profileId");
        // INSERT ... ON CONFLICT DO UPDATE is supported by both SQLite (3.24+) and PostgreSQL.
        jdbc.update("""
                INSERT INTO app_settings (profile_id, input_device_name, output_device_name, master_volume,
                    soundboard_volume, voice_changer_enabled, monitor_enabled, sample_rate, buffer_size,
                    push_to_talk_hotkey)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (profile_id) DO UPDATE SET
                    input_device_name = excluded.input_device_name,
                    output_device_name = excluded.output_device_name,
                    master_volume = excluded.master_volume,
                    soundboard_volume = excluded.soundboard_volume,
                    voice_changer_enabled = excluded.voice_changer_enabled,
                    monitor_enabled = excluded.monitor_enabled,
                    sample_rate = excluded.sample_rate,
                    buffer_size = excluded.buffer_size,
                    push_to_talk_hotkey = excluded.push_to_talk_hotkey
                """,
                s.getProfileId(), cipher.encrypt(s.getInputDeviceName()), cipher.encrypt(s.getOutputDeviceName()),
                s.getMasterVolume(),
                s.getSoundboardVolume(), s.isVoiceChangerEnabled(), s.isMonitorEnabled(),
                (double) s.getSampleRate(), s.getBufferSize(), s.getPushToTalkHotkey());
        return s;
    }

    @Override
    public boolean deleteByProfileId(long profileId) {
        return jdbc.update("DELETE FROM app_settings WHERE profile_id = ?", profileId) > 0;
    }
}
