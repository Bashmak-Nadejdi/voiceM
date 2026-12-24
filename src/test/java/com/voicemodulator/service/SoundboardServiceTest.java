package com.voicemodulator.service;

import com.voicemodulator.exception.DuplicateEntityException;
import com.voicemodulator.exception.EntityNotFoundException;
import com.voicemodulator.exception.ValidationException;
import com.voicemodulator.model.AppSettings;
import com.voicemodulator.model.SoundboardItem;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SoundboardServiceTest extends ServiceTestBase {

    @Test
    void addSoundDerivesNameAndNormalizesHotkey() {
        Path file = wav("air horn.wav");
        SoundboardItem item = soundboard.addSound(defaultId, null, file.toString(), "shift+ctrl+h", 0.8);

        assertEquals("air horn", item.getName());
        assertEquals("CTRL+SHIFT+H", item.getHotkey());
        assertEquals(0.8, item.getVolume());
        assertEquals(file.toAbsolutePath().normalize().toString(), item.getFilePath());
        assertEquals(0, item.getSortOrder());
        assertEquals(1, soundboard.addSound(defaultId, "Second", wav("b.wav").toString(), null, 1).getSortOrder());
    }

    @Test
    void rejectsBadFilesAndValues() throws Exception {
        assertThrows(ValidationException.class, () -> soundboard.addSound(defaultId, "x", "", null, 1));
        assertThrows(ValidationException.class,
                () -> soundboard.addSound(defaultId, "x", dir.resolve("missing.wav").toString(), null, 1));
        Path m4a = Files.writeString(dir.resolve("song.m4a"), "not audio");
        ValidationException e = assertThrows(ValidationException.class,
                () -> soundboard.addSound(defaultId, "x", m4a.toString(), null, 1));
        assertTrue(e.getMessage().contains(".m4a"));
        assertThrows(ValidationException.class, () -> soundboard.addSound(defaultId, "x", wav("v.wav").toString(), null, 1.2));
        assertThrows(ValidationException.class, () -> soundboard.addSound(defaultId, "x", wav("h.wav").toString(), "CTRL+", 1));
        assertThrows(EntityNotFoundException.class, () -> soundboard.addSound(999, "x", wav("p.wav").toString(), null, 1));
    }

    @Test
    void hotkeyConflicts() {
        SoundboardItem a = soundboard.addSound(defaultId, "A", wav("a.wav").toString(), "CTRL+1", 1);
        SoundboardItem b = soundboard.addSound(defaultId, "B", wav("b.wav").toString(), null, 1);

        assertThrows(DuplicateEntityException.class, () -> soundboard.assignHotkey(b.getId(), "control + 1"));
        assertEquals("CTRL+1", soundboard.assignHotkey(a.getId(), "ctrl+1").getHotkey(), "re-assigning own hotkey is fine");

        AppSettings s = profiles.getSettings(defaultId);
        s.setPushToTalkHotkey("F8");
        profiles.updateSettings(s);
        assertThrows(DuplicateEntityException.class, () -> soundboard.assignHotkey(b.getId(), "f8"));

        assertNull(soundboard.assignHotkey(a.getId(), null).getHotkey(), "null clears the hotkey");
        assertEquals("CTRL+1", soundboard.assignHotkey(b.getId(), "CTRL+1").getHotkey());
    }

    @Test
    void findByHotkeyInAnySpelling() {
        soundboard.addSound(defaultId, "A", wav("a.wav").toString(), "ALT+F1", 1);
        assertTrue(soundboard.findByHotkey(defaultId, "option + f1").isPresent());
        assertTrue(soundboard.findByHotkey(defaultId, "F1").isEmpty());
        assertTrue(soundboard.findByHotkey(defaultId, null).isEmpty());
    }

    @Test
    void editRenameVolumeFileAndRemove() {
        SoundboardItem a = soundboard.addSound(defaultId, "A", wav("a.wav").toString(), null, 1);
        soundboard.renameSound(a.getId(), " Renamed ");
        soundboard.setVolume(a.getId(), 0.3);
        Path other = wav("other.wav");
        soundboard.changeFile(a.getId(), other.toString());

        SoundboardItem loaded = soundboard.getSound(a.getId());
        assertEquals("Renamed", loaded.getName());
        assertEquals(0.3, loaded.getVolume());
        assertEquals(other.toAbsolutePath().normalize().toString(), loaded.getFilePath());

        soundboard.removeSound(a.getId());
        assertThrows(EntityNotFoundException.class, () -> soundboard.getSound(a.getId()));
        assertThrows(EntityNotFoundException.class, () -> soundboard.removeSound(a.getId()));
    }

    @Test
    void reorderRequiresExactlyAllIds() {
        long a = soundboard.addSound(defaultId, "A", wav("a.wav").toString(), null, 1).getId();
        long b = soundboard.addSound(defaultId, "B", wav("b.wav").toString(), null, 1).getId();
        long c = soundboard.addSound(defaultId, "C", wav("c.wav").toString(), null, 1).getId();

        List<SoundboardItem> reordered = soundboard.reorder(defaultId, List.of(c, a, b));
        assertEquals(List.of("C", "A", "B"), reordered.stream().map(SoundboardItem::getName).toList());

        assertThrows(ValidationException.class, () -> soundboard.reorder(defaultId, List.of(a, b)));
        assertThrows(ValidationException.class, () -> soundboard.reorder(defaultId, List.of(a, b, b)));
        assertThrows(ValidationException.class, () -> soundboard.reorder(defaultId, List.of(a, b, 999L)));
    }

    @Test
    void recordPlayAndMostPlayed() {
        long a = soundboard.addSound(defaultId, "A", wav("a.wav").toString(), null, 1).getId();
        long b = soundboard.addSound(defaultId, "B", wav("b.wav").toString(), null, 1).getId();
        soundboard.recordPlay(b);
        SoundboardItem afterTwo = soundboard.recordPlay(b);
        soundboard.recordPlay(a);

        assertEquals(2, afterTwo.getPlayCount());
        assertNotNull(afterTwo.getLastPlayedAt());
        assertEquals(List.of("B", "A"), soundboard.mostPlayed(defaultId, 5).stream().map(SoundboardItem::getName).toList());
        assertThrows(EntityNotFoundException.class, () -> soundboard.recordPlay(999));
        assertThrows(ValidationException.class, () -> soundboard.mostPlayed(defaultId, 0));
    }
}
