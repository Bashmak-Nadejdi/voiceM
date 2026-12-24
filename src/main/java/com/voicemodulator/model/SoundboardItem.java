package com.voicemodulator.model;

import java.time.Instant;

/**
 * A sound clip on a profile's soundboard, optionally bound to a global hotkey.
 */
public class SoundboardItem {

    public static final double MIN_VOLUME = 0.0;
    public static final double MAX_VOLUME = 1.0;

    private Long id;
    private Long profileId;
    private String name;
    /** Absolute path to the audio file on disk (WAV/AIFF/AU supported by Java Sound). */
    private String filePath;
    /** Hotkey in a normalized textual form, e.g. "CTRL+SHIFT+1"; {@code null} if unbound. */
    private String hotkey;
    private double volume = 1.0;
    private int playCount;
    private Instant lastPlayedAt;
    private int sortOrder;
    private Instant createdAt;

    public SoundboardItem() {
    }

    public SoundboardItem(Long profileId, String name, String filePath) {
        this.profileId = profileId;
        this.name = name;
        this.filePath = filePath;
    }

    public boolean hasHotkey() {
        return hotkey != null && !hotkey.isBlank();
    }

    /** Registers one playback: increments the counter and stamps the time. */
    public void recordPlay(Instant when) {
        this.playCount++;
        this.lastPlayedAt = when;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getProfileId() {
        return profileId;
    }

    public void setProfileId(Long profileId) {
        this.profileId = profileId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getFilePath() {
        return filePath;
    }

    public void setFilePath(String filePath) {
        this.filePath = filePath;
    }

    public String getHotkey() {
        return hotkey;
    }

    public void setHotkey(String hotkey) {
        this.hotkey = hotkey;
    }

    public double getVolume() {
        return volume;
    }

    public void setVolume(double volume) {
        this.volume = volume;
    }

    public int getPlayCount() {
        return playCount;
    }

    public void setPlayCount(int playCount) {
        this.playCount = playCount;
    }

    public Instant getLastPlayedAt() {
        return lastPlayedAt;
    }

    public void setLastPlayedAt(Instant lastPlayedAt) {
        this.lastPlayedAt = lastPlayedAt;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof SoundboardItem other)) return false;
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        // Constant per class: stays stable when an id is assigned after insert.
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "SoundboardItem{id=" + id + ", profileId=" + profileId + ", name='" + name
                + "', hotkey=" + hotkey + ", volume=" + volume + ", playCount=" + playCount + '}';
    }
}
