package com.voicemodulator.repository;

import com.voicemodulator.exception.DuplicateEntityException;
import com.voicemodulator.model.SoundboardItem;
import com.voicemodulator.model.UserProfile;
import com.voicemodulator.testutil.TestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SoundboardRepositoryTest {

    @TempDir
    Path dir;

    private Database db;
    private SoundboardRepository sounds;
    private long profileId;

    @BeforeEach
    void setUp() {
        db = TestSupport.openDatabase(dir);
        sounds = db.soundboard();
        profileId = db.profiles().save(new UserProfile("A")).getId();
    }

    private SoundboardItem add(String name, String hotkey) {
        SoundboardItem item = new SoundboardItem(profileId, name, "C:/sounds/" + name + ".wav");
        item.setHotkey(hotkey);
        item.setSortOrder(sounds.nextSortOrder(profileId));
        return sounds.save(item);
    }

    @Test
    void insertAndFind() {
        SoundboardItem item = add("Airhorn", "CTRL+1");
        assertNotNull(item.getId());
        SoundboardItem loaded = sounds.findById(item.getId()).orElseThrow();
        assertEquals("Airhorn", loaded.getName());
        assertEquals("CTRL+1", loaded.getHotkey());
        assertEquals(1.0, loaded.getVolume());
        assertEquals(0, loaded.getPlayCount());
        assertTrue(sounds.findByHotkey(profileId, "CTRL+1").isPresent());
    }

    @Test
    void sortOrderAndReordering() {
        SoundboardItem a = add("A", null);
        SoundboardItem b = add("B", null);
        assertEquals(0, a.getSortOrder());
        assertEquals(1, b.getSortOrder());
        assertEquals(2, sounds.nextSortOrder(profileId));

        sounds.updateSortOrder(a.getId(), 5);
        assertEquals(List.of("B", "A"), sounds.findByProfile(profileId).stream().map(SoundboardItem::getName).toList());
    }

    @Test
    void hotkeyIsUniquePerProfile() {
        add("A", "CTRL+1");
        assertThrows(DuplicateEntityException.class, () -> add("B", "CTRL+1"));
        add("C", null);
        add("D", null); // several unbound sounds are fine

        long other = db.profiles().save(new UserProfile("B")).getId();
        SoundboardItem elsewhere = new SoundboardItem(other, "X", "x.wav");
        elsewhere.setHotkey("CTRL+1");
        sounds.save(elsewhere); // same hotkey in another profile is fine
    }

    @Test
    void playCountIsAtomicAndNotResetBySave() {
        SoundboardItem a = add("A", null);
        Instant t = Instant.parse("2026-01-01T10:00:00Z");
        assertTrue(sounds.incrementPlayCount(a.getId(), t));
        assertTrue(sounds.incrementPlayCount(a.getId(), t.plusSeconds(5)));
        assertFalse(sounds.incrementPlayCount(999, t));

        a.setName("Renamed");
        sounds.save(a); // stale in-memory copy with playCount = 0

        SoundboardItem loaded = sounds.findById(a.getId()).orElseThrow();
        assertEquals("Renamed", loaded.getName());
        assertEquals(2, loaded.getPlayCount());
        assertEquals(t.plusSeconds(5), loaded.getLastPlayedAt());
    }

    @Test
    void mostPlayedOrdering() {
        SoundboardItem a = add("A", null);
        SoundboardItem b = add("B", null);
        add("Never", null);
        Instant t = Instant.now();
        sounds.incrementPlayCount(a.getId(), t);
        sounds.incrementPlayCount(b.getId(), t);
        sounds.incrementPlayCount(b.getId(), t);

        assertEquals(List.of("B", "A"), sounds.findMostPlayed(profileId, 10).stream().map(SoundboardItem::getName).toList());
        assertEquals(1, sounds.findMostPlayed(profileId, 1).size());
    }

    @Test
    void deleteAndCascadeWithProfile() {
        SoundboardItem a = add("A", null);
        add("B", null);
        assertTrue(sounds.deleteById(a.getId()));
        assertEquals(1, sounds.countByProfile(profileId));

        db.profiles().deleteById(profileId);
        assertEquals(0, sounds.countByProfile(profileId));
    }
}
