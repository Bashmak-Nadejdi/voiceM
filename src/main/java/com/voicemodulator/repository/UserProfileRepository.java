package com.voicemodulator.repository;

import com.voicemodulator.model.UserProfile;

import java.util.List;
import java.util.Optional;

/** Persistence operations for {@link UserProfile}. */
public interface UserProfileRepository {

    /** Inserts (id == null) or updates the profile; returns it with id and timestamps set. */
    UserProfile save(UserProfile profile);

    Optional<UserProfile> findById(long id);

    /** Exact (case-sensitive) name match; case-insensitive rules belong to the service layer. */
    Optional<UserProfile> findByName(String name);

    /** All profiles ordered by name. */
    List<UserProfile> findAll();

    Optional<UserProfile> findActive();

    /**
     * Makes the given profile the only active one (atomically).
     *
     * @throws com.voicemodulator.exception.EntityNotFoundException if the profile does not exist
     */
    void activate(long profileId);

    /** Sets or clears ({@code null}) the profile's currently selected preset. */
    void updateActivePreset(long profileId, Long presetId);

    boolean deleteById(long id);

    long count();
}
