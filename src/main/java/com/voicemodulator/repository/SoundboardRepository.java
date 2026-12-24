package com.voicemodulator.repository;

import com.voicemodulator.model.SoundboardItem;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Persistence operations for {@link SoundboardItem}s. */
public interface SoundboardRepository {

    SoundboardItem save(SoundboardItem item);

    Optional<SoundboardItem> findById(long id);

    /** The profile's items ordered by {@code sortOrder}, then id. */
    List<SoundboardItem> findByProfile(long profileId);

    Optional<SoundboardItem> findByHotkey(long profileId, String hotkey);

    /** Most played first; ties broken by most recently played. */
    List<SoundboardItem> findMostPlayed(long profileId, int limit);

    /** Atomically increments the play counter and sets last-played time. */
    boolean incrementPlayCount(long id, Instant playedAt);

    boolean updateSortOrder(long id, int sortOrder);

    /** Next free position at the end of the profile's list. */
    int nextSortOrder(long profileId);

    boolean deleteById(long id);

    long countByProfile(long profileId);
}
