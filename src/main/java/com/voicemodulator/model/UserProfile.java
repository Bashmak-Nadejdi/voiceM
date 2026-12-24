package com.voicemodulator.model;

import java.time.Instant;

/**
 * A user profile. Each profile owns its own settings, custom presets,
 * favorites and soundboard. Exactly one profile is active at a time.
 */
public class UserProfile {

    private Long id;
    private String name;
    private boolean active;
    /** Currently selected voice preset; {@code null} means "no effect / clean voice". */
    private Long activePresetId;
    private Instant createdAt;
    private Instant updatedAt;

    public UserProfile() {
    }

    public UserProfile(String name) {
        this.name = name;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Long getActivePresetId() {
        return activePresetId;
    }

    public void setActivePresetId(Long activePresetId) {
        this.activePresetId = activePresetId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public boolean isPersisted() {
        return id != null;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof UserProfile other)) return false;
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        // Constant per class: stays stable when an id is assigned after insert.
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "UserProfile{id=" + id + ", name='" + name + "', active=" + active
                + ", activePresetId=" + activePresetId + '}';
    }

}
