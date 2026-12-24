package com.voicemodulator.report;

import com.voicemodulator.repository.db.JdbcHelper;
import com.voicemodulator.repository.db.RowMapper;

import java.util.List;

/** Reads the report data: every sound joined with the profile that owns it, most played first. */
public final class SoundUsageRepository {

    private static final String SELECT = """
            SELECT p.name AS profile_name, s.name AS sound_name, s.hotkey, s.play_count, s.last_played_at
            FROM soundboard_items s
            JOIN user_profiles p ON p.id = s.profile_id
            """;
    private static final String ORDER = " ORDER BY s.play_count DESC, s.last_played_at DESC, s.name";

    private static final RowMapper<SoundUsage> MAPPER = rs -> new SoundUsage(
            rs.getString("profile_name"), rs.getString("sound_name"), rs.getString("hotkey"),
            rs.getInt("play_count"), JdbcHelper.getInstant(rs, "last_played_at"));

    private final JdbcHelper jdbc;

    public SoundUsageRepository(JdbcHelper jdbc) {
        this.jdbc = jdbc;
    }

    public List<SoundUsage> findAll() {
        return jdbc.query(SELECT + ORDER, MAPPER);
    }

    public List<SoundUsage> findByProfile(long profileId) {
        return jdbc.query(SELECT + " WHERE s.profile_id = ?" + ORDER, MAPPER, profileId);
    }
}