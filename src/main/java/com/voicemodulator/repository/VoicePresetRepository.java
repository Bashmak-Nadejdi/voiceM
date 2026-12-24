package com.voicemodulator.repository;

import com.voicemodulator.model.VoicePreset;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Persistence operations for {@link VoicePreset}s and per-profile favorites. */
public interface VoicePresetRepository {

    VoicePreset save(VoicePreset preset);

    Optional<VoicePreset> findById(long id);

    /** All presets (built-in and every profile's custom ones). */
    List<VoicePreset> findAll();

    List<VoicePreset> findBuiltIn();

    List<VoicePreset> findByOwner(long profileId);

    /** Built-in presets plus the profile's own custom presets. */
    List<VoicePreset> findAvailableFor(long profileId);

    /**
     * Exact-name lookup within one namespace.
     *
     * @param ownerProfileId {@code null} to search built-ins, otherwise that profile's custom presets
     */
    Optional<VoicePreset> findByName(String name, Long ownerProfileId);

    List<VoicePreset> search(PresetSearchCriteria criteria);

    boolean deleteById(long id);

    long countBuiltIn();

    // ---- favorites ----

    /** Idempotent: adding an existing favorite is a no-op. Returns true if it was added. */
    boolean addFavorite(long profileId, long presetId);

    boolean removeFavorite(long profileId, long presetId);

    boolean isFavorite(long profileId, long presetId);

    Set<Long> findFavoriteIds(long profileId);

    List<VoicePreset> findFavorites(long profileId);
}
