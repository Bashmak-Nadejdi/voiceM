package com.voicemodulator.repository.jdbc;

import com.voicemodulator.exception.EntityNotFoundException;
import com.voicemodulator.model.VoiceCategory;
import com.voicemodulator.model.VoicePreset;
import com.voicemodulator.repository.PresetSearchCriteria;
import com.voicemodulator.repository.VoicePresetRepository;
import com.voicemodulator.repository.db.JdbcHelper;
import com.voicemodulator.repository.db.RowMapper;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

public class JdbcVoicePresetRepository extends AbstractJdbcRepository implements VoicePresetRepository {

    private static final String COLUMNS = "p.id, p.name, p.description, p.category, p.pitch_semitones, p.gain_db, "
            + "p.delay_ms, p.delay_feedback, p.delay_mix, p.reverb_mix, p.distortion, "
            + "p.low_cut_hz, p.high_cut_hz, p.ring_mod_hz, p.ring_mod_mix, p.tremolo_hz, p.tremolo_depth, "
            + "p.vibrato_hz, p.vibrato_depth, p.chorus_mix, p.bitcrush, "
            + "p.formant_semitones, p.whisper, p.robot, p.pitch_jump, p.stutter, "
            + "p.harmony_1_semitones, p.harmony_2_semitones, p.harmony_mix, p.flanger_hz, p.flanger_mix, p.dropout, p.hiss, "
            + "p.is_built_in, "
            + "p.owner_profile_id, p.created_at, p.updated_at";

    /** Built-ins first, then alphabetical. */
    private static final String ORDER = " ORDER BY p.is_built_in DESC, p.name, p.id";

    private static final RowMapper<VoicePreset> MAPPER = rs -> {
        VoicePreset p = new VoicePreset();
        p.setId(rs.getLong("id"));
        p.setName(rs.getString("name"));
        p.setDescription(rs.getString("description"));
        p.setCategory(VoiceCategory.fromString(rs.getString("category")));
        p.setPitchSemitones(rs.getDouble("pitch_semitones"));
        p.setGainDb(rs.getDouble("gain_db"));
        p.setDelayMs(rs.getInt("delay_ms"));
        p.setDelayFeedback(rs.getDouble("delay_feedback"));
        p.setDelayMix(rs.getDouble("delay_mix"));
        p.setReverbMix(rs.getDouble("reverb_mix"));
        p.setDistortion(rs.getDouble("distortion"));
        p.setLowCutHz(rs.getDouble("low_cut_hz"));
        p.setHighCutHz(rs.getDouble("high_cut_hz"));
        p.setRingModHz(rs.getDouble("ring_mod_hz"));
        p.setRingModMix(rs.getDouble("ring_mod_mix"));
        p.setTremoloHz(rs.getDouble("tremolo_hz"));
        p.setTremoloDepth(rs.getDouble("tremolo_depth"));
        p.setVibratoHz(rs.getDouble("vibrato_hz"));
        p.setVibratoDepth(rs.getDouble("vibrato_depth"));
        p.setChorusMix(rs.getDouble("chorus_mix"));
        p.setBitcrush(rs.getDouble("bitcrush"));
        p.setFormantSemitones(rs.getDouble("formant_semitones"));
        p.setWhisper(rs.getDouble("whisper"));
        p.setRobot(rs.getDouble("robot"));
        p.setPitchJump(rs.getDouble("pitch_jump"));
        p.setStutter(rs.getDouble("stutter"));
        p.setHarmony1Semitones(rs.getDouble("harmony_1_semitones"));
        p.setHarmony2Semitones(rs.getDouble("harmony_2_semitones"));
        p.setHarmonyMix(rs.getDouble("harmony_mix"));
        p.setFlangerHz(rs.getDouble("flanger_hz"));
        p.setFlangerMix(rs.getDouble("flanger_mix"));
        p.setDropout(rs.getDouble("dropout"));
        p.setHiss(rs.getDouble("hiss"));
        p.setBuiltIn(JdbcHelper.getBool(rs, "is_built_in"));
        p.setOwnerProfileId(JdbcHelper.getNullableLong(rs, "owner_profile_id"));
        p.setCreatedAt(JdbcHelper.getInstant(rs, "created_at"));
        p.setUpdatedAt(JdbcHelper.getInstant(rs, "updated_at"));
        return p;
    };

    public JdbcVoicePresetRepository(JdbcHelper jdbc) {
        this(jdbc, Clock.systemUTC());
    }

    public JdbcVoicePresetRepository(JdbcHelper jdbc, Clock clock) {
        super(jdbc, clock);
    }

    @Override
    public VoicePreset save(VoicePreset p) {
        Instant now = now();
        if (p.getId() == null) {
            Instant created = p.getCreatedAt() != null ? p.getCreatedAt() : now;
            long id = jdbc.insert("""
                    INSERT INTO voice_presets (name, description, category, pitch_semitones, gain_db, delay_ms,
                        delay_feedback, delay_mix, reverb_mix, distortion, low_cut_hz, high_cut_hz, ring_mod_hz,
                        ring_mod_mix, tremolo_hz, tremolo_depth, vibrato_hz, vibrato_depth, chorus_mix, bitcrush,
                        formant_semitones, whisper, robot, pitch_jump, stutter,
                        harmony_1_semitones, harmony_2_semitones, harmony_mix, flanger_hz, flanger_mix, dropout, hiss,
                        is_built_in, owner_profile_id, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    p.getName(), p.getDescription(), p.getCategory(), p.getPitchSemitones(), p.getGainDb(),
                    p.getDelayMs(), p.getDelayFeedback(), p.getDelayMix(), p.getReverbMix(), p.getDistortion(),
                    p.getLowCutHz(), p.getHighCutHz(), p.getRingModHz(), p.getRingModMix(), p.getTremoloHz(),
                    p.getTremoloDepth(), p.getVibratoHz(), p.getVibratoDepth(), p.getChorusMix(), p.getBitcrush(),
                    p.getFormantSemitones(), p.getWhisper(), p.getRobot(), p.getPitchJump(), p.getStutter(),
                    p.getHarmony1Semitones(), p.getHarmony2Semitones(), p.getHarmonyMix(), p.getFlangerHz(), p.getFlangerMix(),
                    p.getDropout(), p.getHiss(),
                    p.isBuiltIn(), p.getOwnerProfileId(), created, now);
            p.setId(id);
            p.setCreatedAt(created);
        } else {
            int rows = jdbc.update("""
                    UPDATE voice_presets SET name = ?, description = ?, category = ?, pitch_semitones = ?,
                        gain_db = ?, delay_ms = ?, delay_feedback = ?, delay_mix = ?, reverb_mix = ?,
                        distortion = ?, low_cut_hz = ?, high_cut_hz = ?, ring_mod_hz = ?, ring_mod_mix = ?,
                        tremolo_hz = ?, tremolo_depth = ?, vibrato_hz = ?, vibrato_depth = ?, chorus_mix = ?,
                        bitcrush = ?, formant_semitones = ?, whisper = ?, robot = ?, pitch_jump = ?, stutter = ?,
                        harmony_1_semitones = ?, harmony_2_semitones = ?, harmony_mix = ?, flanger_hz = ?,
                        flanger_mix = ?, dropout = ?, hiss = ?,
                        is_built_in = ?, owner_profile_id = ?, updated_at = ?
                    WHERE id = ?
                    """,
                    p.getName(), p.getDescription(), p.getCategory(), p.getPitchSemitones(), p.getGainDb(),
                    p.getDelayMs(), p.getDelayFeedback(), p.getDelayMix(), p.getReverbMix(), p.getDistortion(),
                    p.getLowCutHz(), p.getHighCutHz(), p.getRingModHz(), p.getRingModMix(), p.getTremoloHz(),
                    p.getTremoloDepth(), p.getVibratoHz(), p.getVibratoDepth(), p.getChorusMix(), p.getBitcrush(),
                    p.getFormantSemitones(), p.getWhisper(), p.getRobot(), p.getPitchJump(), p.getStutter(),
                    p.getHarmony1Semitones(), p.getHarmony2Semitones(), p.getHarmonyMix(), p.getFlangerHz(), p.getFlangerMix(),
                    p.getDropout(), p.getHiss(),
                    p.isBuiltIn(), p.getOwnerProfileId(), now, p.getId());
            if (rows == 0) {
                throw new EntityNotFoundException("VoicePreset", p.getId());
            }
        }
        p.setUpdatedAt(now);
        return p;
    }

    @Override
    public Optional<VoicePreset> findById(long id) {
        return jdbc.queryOne("SELECT " + COLUMNS + " FROM voice_presets p WHERE p.id = ?", MAPPER, id);
    }

    @Override
    public List<VoicePreset> findAll() {
        return jdbc.query("SELECT " + COLUMNS + " FROM voice_presets p" + ORDER, MAPPER);
    }

    @Override
    public List<VoicePreset> findBuiltIn() {
        return jdbc.query("SELECT " + COLUMNS + " FROM voice_presets p WHERE p.is_built_in = 1" + ORDER, MAPPER);
    }

    @Override
    public List<VoicePreset> findByOwner(long profileId) {
        return jdbc.query("SELECT " + COLUMNS + " FROM voice_presets p WHERE p.owner_profile_id = ?" + ORDER,
                MAPPER, profileId);
    }

    @Override
    public List<VoicePreset> findAvailableFor(long profileId) {
        return jdbc.query("SELECT " + COLUMNS + " FROM voice_presets p "
                + "WHERE p.is_built_in = 1 OR p.owner_profile_id = ?" + ORDER, MAPPER, profileId);
    }

    @Override
    public Optional<VoicePreset> findByName(String name, Long ownerProfileId) {
        if (ownerProfileId == null) {
            return jdbc.queryOne("SELECT " + COLUMNS + " FROM voice_presets p "
                    + "WHERE p.owner_profile_id IS NULL AND p.name = ?", MAPPER, name);
        }
        return jdbc.queryOne("SELECT " + COLUMNS + " FROM voice_presets p "
                + "WHERE p.owner_profile_id = ? AND p.name = ?", MAPPER, ownerProfileId, name);
    }

    @Override
    public List<VoicePreset> search(PresetSearchCriteria c) {
        if (c.favoritesOnly() && c.profileId() == null) {
            throw new IllegalArgumentException("favoritesOnly requires profileId");
        }
        StringBuilder sql = new StringBuilder("SELECT " + COLUMNS + " FROM voice_presets p WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (c.profileId() != null) {
            sql.append(" AND (p.is_built_in = 1 OR p.owner_profile_id = ?)");
            params.add(c.profileId());
        }
        if (c.category() != null) {
            sql.append(" AND p.category = ?");
            params.add(c.category());
        }
        if (c.customOnly()) {
            sql.append(" AND p.is_built_in = 0");
        }
        if (c.favoritesOnly()) {
            sql.append(" AND EXISTS (SELECT 1 FROM profile_favorite_presets f "
                    + "WHERE f.preset_id = p.id AND f.profile_id = ?)");
            params.add(c.profileId());
        }
        sql.append(ORDER);
        List<VoicePreset> rows = jdbc.query(sql.toString(), MAPPER, params.toArray());

        // Text matching is done in Java: SQLite's LOWER()/LIKE fold only ASCII,
        // which would break case-insensitive search for e.g. Cyrillic names.
        if (c.text() == null || c.text().isBlank()) {
            return rows;
        }
        String needle = c.text().strip().toLowerCase(Locale.ROOT);
        return rows.stream()
                .filter(p -> containsIgnoreCase(p.getName(), needle) || containsIgnoreCase(p.getDescription(), needle))
                .toList();
    }

    private static boolean containsIgnoreCase(String haystack, String lowerNeedle) {
        return haystack != null && haystack.toLowerCase(Locale.ROOT).contains(lowerNeedle);
    }

    @Override
    public boolean deleteById(long id) {
        return jdbc.update("DELETE FROM voice_presets WHERE id = ?", id) > 0;
    }

    @Override
    public long countBuiltIn() {
        return jdbc.queryLong("SELECT COUNT(*) FROM voice_presets WHERE is_built_in = 1");
    }

    // ---- favorites ----

    @Override
    public boolean addFavorite(long profileId, long presetId) {
        // Portable "insert if absent" (avoids INSERT OR IGNORE / ON CONFLICT DO NOTHING dialect differences).
        return jdbc.update("""
                INSERT INTO profile_favorite_presets (profile_id, preset_id, created_at)
                SELECT ?, ?, ?
                WHERE NOT EXISTS (SELECT 1 FROM profile_favorite_presets WHERE profile_id = ? AND preset_id = ?)
                """, profileId, presetId, now(), profileId, presetId) > 0;
    }

    @Override
    public boolean removeFavorite(long profileId, long presetId) {
        return jdbc.update("DELETE FROM profile_favorite_presets WHERE profile_id = ? AND preset_id = ?",
                profileId, presetId) > 0;
    }

    @Override
    public boolean isFavorite(long profileId, long presetId) {
        return jdbc.queryLong("SELECT COUNT(*) FROM profile_favorite_presets WHERE profile_id = ? AND preset_id = ?",
                profileId, presetId) > 0;
    }

    @Override
    public Set<Long> findFavoriteIds(long profileId) {
        return new LinkedHashSet<>(jdbc.query(
                "SELECT preset_id FROM profile_favorite_presets WHERE profile_id = ? ORDER BY created_at, preset_id",
                rs -> rs.getLong(1), profileId));
    }

    @Override
    public List<VoicePreset> findFavorites(long profileId) {
        return jdbc.query("SELECT " + COLUMNS + " FROM voice_presets p "
                + "JOIN profile_favorite_presets f ON f.preset_id = p.id "
                + "WHERE f.profile_id = ?" + ORDER, MAPPER, profileId);
    }
}
