package com.voicemodulator.repository.jdbc;

import com.voicemodulator.exception.EntityNotFoundException;
import com.voicemodulator.model.SoundboardItem;
import com.voicemodulator.repository.SoundboardRepository;
import com.voicemodulator.repository.db.JdbcHelper;
import com.voicemodulator.security.FieldCipher;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public class JdbcSoundboardRepository extends AbstractJdbcRepository implements SoundboardRepository {

    private static final String COLUMNS = "id, profile_id, name, file_path, hotkey, volume, play_count, "
            + "last_played_at, sort_order, created_at";

    private final FieldCipher cipher;

    private SoundboardItem map(ResultSet rs) throws SQLException {
        SoundboardItem i = new SoundboardItem();
        i.setId(rs.getLong("id"));
        i.setProfileId(rs.getLong("profile_id"));
        i.setName(rs.getString("name"));
        i.setFilePath(cipher.decrypt(rs.getString("file_path")));
        i.setHotkey(rs.getString("hotkey"));
        i.setVolume(rs.getDouble("volume"));
        i.setPlayCount(rs.getInt("play_count"));
        i.setLastPlayedAt(JdbcHelper.getInstant(rs, "last_played_at"));
        i.setSortOrder(rs.getInt("sort_order"));
        i.setCreatedAt(JdbcHelper.getInstant(rs, "created_at"));
        return i;
    }

    public JdbcSoundboardRepository(JdbcHelper jdbc, FieldCipher cipher) {
        this(jdbc, cipher, Clock.systemUTC());
    }

    public JdbcSoundboardRepository(JdbcHelper jdbc, FieldCipher cipher, Clock clock) {
        super(jdbc, clock);
        this.cipher = cipher;
    }

    @Override
    public SoundboardItem save(SoundboardItem i) {
        if (i.getId() == null) {
            Instant created = i.getCreatedAt() != null ? i.getCreatedAt() : now();
            long id = jdbc.insert("""
                    INSERT INTO soundboard_items (profile_id, name, file_path, hotkey, volume, play_count,
                        last_played_at, sort_order, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    i.getProfileId(), i.getName(), cipher.encrypt(i.getFilePath()), i.getHotkey(), i.getVolume(),
                    i.getPlayCount(), i.getLastPlayedAt(), i.getSortOrder(), created);
            i.setId(id);
            i.setCreatedAt(created);
        } else {
            // play_count / last_played_at are owned by incrementPlayCount() and are not overwritten here,
            // so saving a stale in-memory copy can't roll the counter back.
            int rows = jdbc.update("""
                    UPDATE soundboard_items SET profile_id = ?, name = ?, file_path = ?, hotkey = ?, volume = ?,
                        sort_order = ?
                    WHERE id = ?
                    """,
                    i.getProfileId(), i.getName(), cipher.encrypt(i.getFilePath()), i.getHotkey(), i.getVolume(),
                    i.getSortOrder(), i.getId());
            if (rows == 0) {
                throw new EntityNotFoundException("SoundboardItem", i.getId());
            }
        }
        return i;
    }

    @Override
    public Optional<SoundboardItem> findById(long id) {
        return jdbc.queryOne("SELECT " + COLUMNS + " FROM soundboard_items WHERE id = ?", this::map, id);
    }

    @Override
    public List<SoundboardItem> findByProfile(long profileId) {
        return jdbc.query("SELECT " + COLUMNS + " FROM soundboard_items WHERE profile_id = ? "
                + "ORDER BY sort_order, id", this::map, profileId);
    }

    @Override
    public Optional<SoundboardItem> findByHotkey(long profileId, String hotkey) {
        return jdbc.queryOne("SELECT " + COLUMNS + " FROM soundboard_items WHERE profile_id = ? AND hotkey = ?",
                this::map, profileId, hotkey);
    }

    @Override
    public List<SoundboardItem> findMostPlayed(long profileId, int limit) {
        return jdbc.query("SELECT " + COLUMNS + " FROM soundboard_items WHERE profile_id = ? AND play_count > 0 "
                + "ORDER BY play_count DESC, last_played_at DESC, id LIMIT ?", this::map, profileId, limit);
    }

    @Override
    public boolean incrementPlayCount(long id, Instant playedAt) {
        return jdbc.update("UPDATE soundboard_items SET play_count = play_count + 1, last_played_at = ? WHERE id = ?",
                playedAt, id) > 0;
    }

    @Override
    public boolean updateSortOrder(long id, int sortOrder) {
        return jdbc.update("UPDATE soundboard_items SET sort_order = ? WHERE id = ?", sortOrder, id) > 0;
    }

    @Override
    public int nextSortOrder(long profileId) {
        return (int) jdbc.queryLong(
                "SELECT COALESCE(MAX(sort_order) + 1, 0) FROM soundboard_items WHERE profile_id = ?", profileId);
    }

    @Override
    public boolean deleteById(long id) {
        return jdbc.update("DELETE FROM soundboard_items WHERE id = ?", id) > 0;
    }

    @Override
    public long countByProfile(long profileId) {
        return jdbc.queryLong("SELECT COUNT(*) FROM soundboard_items WHERE profile_id = ?", profileId);
    }
}
