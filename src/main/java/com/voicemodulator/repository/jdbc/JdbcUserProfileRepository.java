package com.voicemodulator.repository.jdbc;

import com.voicemodulator.exception.EntityNotFoundException;
import com.voicemodulator.model.UserProfile;
import com.voicemodulator.repository.UserProfileRepository;
import com.voicemodulator.repository.db.JdbcHelper;
import com.voicemodulator.repository.db.RowMapper;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public class JdbcUserProfileRepository extends AbstractJdbcRepository implements UserProfileRepository {

    private static final String COLUMNS = "id, name, is_active, active_preset_id, created_at, updated_at";

    private static final RowMapper<UserProfile> MAPPER = rs -> {
        UserProfile p = new UserProfile();
        p.setId(rs.getLong("id"));
        p.setName(rs.getString("name"));
        p.setActive(JdbcHelper.getBool(rs, "is_active"));
        p.setActivePresetId(JdbcHelper.getNullableLong(rs, "active_preset_id"));
        p.setCreatedAt(JdbcHelper.getInstant(rs, "created_at"));
        p.setUpdatedAt(JdbcHelper.getInstant(rs, "updated_at"));
        return p;
    };

    public JdbcUserProfileRepository(JdbcHelper jdbc) {
        this(jdbc, Clock.systemUTC());
    }

    public JdbcUserProfileRepository(JdbcHelper jdbc, Clock clock) {
        super(jdbc, clock);
    }

    @Override
    public UserProfile save(UserProfile profile) {
        Instant now = now();
        if (profile.getId() == null) {
            Instant created = profile.getCreatedAt() != null ? profile.getCreatedAt() : now;
            long id = jdbc.insert(
                    "INSERT INTO user_profiles (name, is_active, active_preset_id, created_at, updated_at) "
                            + "VALUES (?, ?, ?, ?, ?)",
                    profile.getName(), profile.isActive(), profile.getActivePresetId(), created, now);
            profile.setId(id);
            profile.setCreatedAt(created);
        } else {
            int rows = jdbc.update(
                    "UPDATE user_profiles SET name = ?, is_active = ?, active_preset_id = ?, updated_at = ? WHERE id = ?",
                    profile.getName(), profile.isActive(), profile.getActivePresetId(), now, profile.getId());
            if (rows == 0) {
                throw new EntityNotFoundException("UserProfile", profile.getId());
            }
        }
        profile.setUpdatedAt(now);
        return profile;
    }

    @Override
    public Optional<UserProfile> findById(long id) {
        return jdbc.queryOne("SELECT " + COLUMNS + " FROM user_profiles WHERE id = ?", MAPPER, id);
    }

    @Override
    public Optional<UserProfile> findByName(String name) {
        return jdbc.queryOne("SELECT " + COLUMNS + " FROM user_profiles WHERE name = ?", MAPPER, name);
    }

    @Override
    public List<UserProfile> findAll() {
        return jdbc.query("SELECT " + COLUMNS + " FROM user_profiles ORDER BY name, id", MAPPER);
    }

    @Override
    public Optional<UserProfile> findActive() {
        return jdbc.queryOne("SELECT " + COLUMNS + " FROM user_profiles WHERE is_active = 1", MAPPER);
    }

    @Override
    public void activate(long profileId) {
        jdbc.connections().runInTransaction(() -> {
            Instant now = now();
            // Deactivate first: the partial unique index allows only one active row at any moment.
            jdbc.update("UPDATE user_profiles SET is_active = 0, updated_at = ? WHERE is_active = 1 AND id <> ?",
                    now, profileId);
            int rows = jdbc.update("UPDATE user_profiles SET is_active = 1, updated_at = ? WHERE id = ?",
                    now, profileId);
            if (rows == 0) {
                throw new EntityNotFoundException("UserProfile", profileId); // rolls back the deactivation
            }
        });
    }

    @Override
    public void updateActivePreset(long profileId, Long presetId) {
        int rows = jdbc.update("UPDATE user_profiles SET active_preset_id = ?, updated_at = ? WHERE id = ?",
                presetId, now(), profileId);
        if (rows == 0) {
            throw new EntityNotFoundException("UserProfile", profileId);
        }
    }

    @Override
    public boolean deleteById(long id) {
        return jdbc.update("DELETE FROM user_profiles WHERE id = ?", id) > 0;
    }

    @Override
    public long count() {
        return jdbc.queryLong("SELECT COUNT(*) FROM user_profiles");
    }
}
