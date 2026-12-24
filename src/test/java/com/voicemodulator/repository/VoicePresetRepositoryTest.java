package com.voicemodulator.repository;

import com.voicemodulator.exception.DatabaseException;
import com.voicemodulator.exception.DuplicateEntityException;
import com.voicemodulator.model.UserProfile;
import com.voicemodulator.model.VoiceCategory;
import com.voicemodulator.model.VoicePreset;
import com.voicemodulator.testutil.TestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VoicePresetRepositoryTest {

    @TempDir
    Path dir;

    private Database db;
    private VoicePresetRepository presets;
    private UserProfile alice;
    private UserProfile bob;

    @BeforeEach
    void setUp() {
        db = TestSupport.openDatabase(dir);
        presets = db.presets();
        alice = db.profiles().save(new UserProfile("Alice"));
        bob = db.profiles().save(new UserProfile("Bob"));
    }

    private VoicePreset custom(String name, UserProfile owner) {
        VoicePreset p = new VoicePreset(name, VoiceCategory.CUSTOM).withPitch(-3).withReverb(0.2);
        p.setOwnerProfileId(owner.getId());
        return presets.save(p);
    }

    @Test
    void seededPresetsAreBuiltInAndOrderedFirst() {
        custom("Aaa first alphabetically", alice);
        List<VoicePreset> all = presets.findAvailableFor(alice.getId());
        assertEquals(27, all.size());
        assertTrue(all.get(0).isBuiltIn(), "built-ins are listed before custom presets");
        assertFalse(all.get(26).isBuiltIn());
        assertTrue(presets.findBuiltIn().stream().allMatch(p -> p.getOwnerProfileId() == null));
    }

    @Test
    void roundTripsAllFields() {
        VoicePreset p = new VoicePreset("Full", VoiceCategory.ROBOTIC)
                .withPitch(2.5).withGain(-3).withDelay(120, 0.4, 0.3).withReverb(0.5).withDistortion(0.1)
                .withBand(250, 3200).withRingMod(90, 0.6).withTremolo(7, 0.4).withVibrato(5, 0.3)
                .withChorus(0.45).withBitcrush(0.2)
                .withHarmony(-12, 7, 0.4).withFlanger(0.25, 0.9).withDropout(0.8).withHiss(0.2)
                .withDescription("desc");
        p.setOwnerProfileId(alice.getId());
        presets.save(p);

        VoicePreset l = presets.findById(p.getId()).orElseThrow();
        assertEquals("Full", l.getName());
        assertEquals(VoiceCategory.ROBOTIC, l.getCategory());
        assertEquals(2.5, l.getPitchSemitones());
        assertEquals(-3, l.getGainDb());
        assertEquals(120, l.getDelayMs());
        assertEquals(0.4, l.getDelayFeedback());
        assertEquals(0.3, l.getDelayMix());
        assertEquals(0.5, l.getReverbMix());
        assertEquals(0.1, l.getDistortion());
        assertEquals(250, l.getLowCutHz());
        assertEquals(-12, l.getHarmony1Semitones());
        assertEquals(7, l.getHarmony2Semitones());
        assertEquals(0.4, l.getHarmonyMix());
        assertEquals(0.25, l.getFlangerHz());
        assertEquals(0.9, l.getFlangerMix());
        assertEquals(0.8, l.getDropout());
        assertEquals(0.2, l.getHiss());
        assertEquals(3200, l.getHighCutHz());
        assertEquals(90, l.getRingModHz());
        assertEquals(0.6, l.getRingModMix());
        assertEquals(7, l.getTremoloHz());
        assertEquals(0.4, l.getTremoloDepth());
        assertEquals(5, l.getVibratoHz());
        assertEquals(0.3, l.getVibratoDepth());
        assertEquals(0.45, l.getChorusMix());
        assertEquals(0.2, l.getBitcrush());
        assertEquals("desc", l.getDescription());
        assertEquals(alice.getId(), l.getOwnerProfileId());
    }

    @Test
    void customPresetsAreVisibleOnlyToOwner() {
        custom("Mine", alice);
        assertEquals(27, presets.findAvailableFor(alice.getId()).size());
        assertEquals(26, presets.findAvailableFor(bob.getId()).size());
        assertEquals(1, presets.findByOwner(alice.getId()).size());
    }

    @Test
    void sameCustomNameAllowedForDifferentOwnersOnly() {
        custom("Shared name", alice);
        custom("Shared name", bob);
        assertThrows(DuplicateEntityException.class, () -> custom("Shared name", alice));
    }

    @Test
    void searchByTextCategoryAndFavorites() {
        VoicePreset mine = custom("Мой Робот", alice);
        long a = alice.getId();

        assertEquals(List.of("Гелиевый робот", "Сломанный робот", "Мой Робот"), presets.search(PresetSearchCriteria.forProfile(a).withText("РОБОТ"))
                .stream().map(VoicePreset::getName).toList(),
                "Cyrillic search is case-insensitive and matches the description too ('Жестяной робот')");
        assertEquals(List.of("Пришелец с эхом"), presets.search(PresetSearchCriteria.forProfile(a).withText("ЛЕТАЮЩЕЙ тарелки"))
                .stream().map(VoicePreset::getName).toList(), "matches description too");
        assertEquals(26, presets.search(PresetSearchCriteria.forProfile(a).withCategory(VoiceCategory.BASIC)).size());
        assertEquals(1, presets.search(PresetSearchCriteria.forProfile(a).customOnly(true)).size());

        presets.addFavorite(a, mine.getId());
        assertEquals(List.of(mine.getId()),
                presets.search(PresetSearchCriteria.forProfile(a).favoritesOnly(true)).stream().map(VoicePreset::getId).toList());
        assertTrue(presets.search(PresetSearchCriteria.forProfile(bob.getId()).favoritesOnly(true)).isEmpty());
    }

    @Test
    void favoritesOnlyRequiresProfile() {
        assertThrows(IllegalArgumentException.class,
                () -> presets.search(new PresetSearchCriteria(null, null, null, true, false)));
    }

    @Test
    void favoritesAreIdempotentAndCascade() {
        VoicePreset robot = presets.findByName("Гелиевый робот", null).orElseThrow();
        VoicePreset mine = custom("Mine", alice);
        long a = alice.getId();

        assertTrue(presets.addFavorite(a, robot.getId()));
        assertFalse(presets.addFavorite(a, robot.getId()), "second add is a no-op");
        assertTrue(presets.addFavorite(a, mine.getId()));
        assertEquals(2, presets.findFavoriteIds(a).size());
        assertTrue(presets.isFavorite(a, robot.getId()));

        presets.deleteById(mine.getId());
        assertEquals(1, presets.findFavorites(a).size(), "favorite rows cascade when the preset is deleted");

        assertTrue(presets.removeFavorite(a, robot.getId()));
        assertFalse(presets.removeFavorite(a, robot.getId()));
    }

    @Test
    void databaseRejectsInvalidPresets() {
        VoicePreset outOfRange = new VoicePreset("Bad", VoiceCategory.CUSTOM).withPitch(48);
        outOfRange.setOwnerProfileId(alice.getId());
        assertThrows(DatabaseException.class, () -> presets.save(outOfRange));

        VoicePreset ownerless = new VoicePreset("Orphan", VoiceCategory.CUSTOM);
        ownerless.setBuiltIn(false);
        assertThrows(DatabaseException.class, () -> presets.save(ownerless), "custom preset needs an owner");
    }

    @Test
    void deletingOwnerDeletesCustomPresets() {
        VoicePreset mine = custom("Mine", alice);
        db.profiles().deleteById(alice.getId());
        assertTrue(presets.findById(mine.getId()).isEmpty());
    }
}
