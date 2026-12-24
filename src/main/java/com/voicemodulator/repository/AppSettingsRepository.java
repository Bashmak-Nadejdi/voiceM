package com.voicemodulator.repository;

import com.voicemodulator.model.AppSettings;

import java.util.Optional;

/** Persistence operations for per-profile {@link AppSettings}. */
public interface AppSettingsRepository {

    Optional<AppSettings> findByProfileId(long profileId);

    /** Insert-or-update keyed by {@code profileId}. */
    AppSettings save(AppSettings settings);

    boolean deleteByProfileId(long profileId);
}
