package com.voicemodulator.service;

import com.voicemodulator.exception.DuplicateEntityException;
import com.voicemodulator.exception.EntityNotFoundException;
import com.voicemodulator.exception.OperationNotAllowedException;
import com.voicemodulator.exception.ValidationException;
import com.voicemodulator.model.UserProfile;
import com.voicemodulator.model.VoiceCategory;
import com.voicemodulator.model.VoicePreset;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VoiceCatalogServiceTest extends ServiceTestBase {

    private VoicePreset builtIn(String name) {
        return catalog.search(defaultId, name, null, false).stream()
                .filter(p -> p.getName().equals(name)).findFirst().orElseThrow();
    }

    @Test
    void listsAndFilters() {
        assertEquals(26, catalog.listAvailable(defaultId).size());
        assertEquals(26, catalog.search(defaultId, null, VoiceCategory.BASIC, false).size());
        assertEquals(List.of("Гелиевый робот", "Сломанный робот"), catalog.search(defaultId, "робот", null, false).stream().map(VoicePreset::getName).toList());
        assertTrue(catalog.search(defaultId, "no such voice", null, false).isEmpty());
    }

    @Test
    void createCustomPresetValidatesAndForcesOwnership() {
        VoicePreset draft = new VoicePreset("  Мой голос ", null).withPitch(-4).withGain(2);
        draft.setBuiltIn(true);          // ignored
        draft.setOwnerProfileId(12345L); // ignored
        VoicePreset saved = catalog.createCustomPreset(defaultId, draft);

        assertEquals("Мой голос", saved.getName());
        assertFalse(saved.isBuiltIn());
        assertEquals(defaultId, saved.getOwnerProfileId());
        assertEquals(VoiceCategory.CUSTOM, saved.getCategory());
        assertEquals(1, catalog.listCustom(defaultId).size());
    }

    @Test
    void invalidParametersAreAllReported() {
        VoicePreset bad = new VoicePreset("", VoiceCategory.CUSTOM).withPitch(30).withGain(-40)
                .withDelay(5000, 1.5, 2).withReverb(-1).withDistortion(Double.NaN);
        ValidationException e = assertThrows(ValidationException.class, () -> catalog.createCustomPreset(defaultId, bad));
        assertEquals(8, e.getViolations().size(), e.getViolations().toString());
    }

    @Test
    void customNamesMustNotClashWithVisiblePresets() {
        assertThrows(DuplicateEntityException.class,
                () -> catalog.createCustomPreset(defaultId, new VoicePreset("ГЕЛИЕВЫЙ РОБОТ", VoiceCategory.CUSTOM)));
        catalog.createCustomPreset(defaultId, new VoicePreset("Mine", VoiceCategory.CUSTOM));
        assertThrows(DuplicateEntityException.class,
                () -> catalog.createCustomPreset(defaultId, new VoicePreset("mine", VoiceCategory.CUSTOM)));
    }

    @Test
    void builtInsAreReadOnly() {
        VoicePreset robot = builtIn("Гелиевый робот");
        assertThrows(OperationNotAllowedException.class, () -> catalog.updateCustomPreset(defaultId, robot.getId(), robot));
        assertThrows(OperationNotAllowedException.class, () -> catalog.deleteCustomPreset(defaultId, robot.getId()));
    }

    @Test
    void duplicateGeneratesUniqueNamesAndKeepsParameters() {
        VoicePreset robot = builtIn("Гелиевый робот");
        VoicePreset c1 = catalog.duplicatePreset(defaultId, robot.getId(), null);
        VoicePreset c2 = catalog.duplicatePreset(defaultId, robot.getId(), "");
        VoicePreset c3 = catalog.duplicatePreset(defaultId, robot.getId(), "Robo 2000");

        assertEquals("Гелиевый робот (copy)", c1.getName());
        assertEquals("Гелиевый робот (copy 2)", c2.getName());
        assertEquals("Robo 2000", c3.getName());
        assertEquals(robot.getDelayMs(), c1.getDelayMs());
        assertEquals(robot.getCategory(), c1.getCategory());
        assertFalse(c1.isBuiltIn());
    }

    @Test
    void updateCustomPreset() {
        VoicePreset mine = catalog.createCustomPreset(defaultId, new VoicePreset("Mine", VoiceCategory.CUSTOM));
        VoicePreset changes = new VoicePreset("Mine v2", VoiceCategory.FUNNY).withPitch(9).withReverb(0.3);
        VoicePreset updated = catalog.updateCustomPreset(defaultId, mine.getId(), changes);

        assertEquals("Mine v2", updated.getName());
        assertEquals(VoiceCategory.FUNNY, updated.getCategory());
        assertEquals(9, catalog.getPreset(defaultId, mine.getId()).getPitchSemitones());
        // renaming to its own name with a different case is fine
        catalog.updateCustomPreset(defaultId, mine.getId(), new VoicePreset("MINE V2", VoiceCategory.FUNNY));
    }

    @Test
    void otherProfilesPresetsAreInvisible() {
        UserProfile other = profiles.createProfile("Other");
        VoicePreset theirs = catalog.createCustomPreset(other.getId(), new VoicePreset("Secret", VoiceCategory.CUSTOM));

        assertThrows(EntityNotFoundException.class, () -> catalog.getPreset(defaultId, theirs.getId()));
        assertThrows(EntityNotFoundException.class, () -> catalog.deleteCustomPreset(defaultId, theirs.getId()));
        assertThrows(EntityNotFoundException.class, () -> catalog.selectActivePreset(defaultId, theirs.getId()));
        assertThrows(EntityNotFoundException.class, () -> catalog.addFavorite(defaultId, theirs.getId()));
        // same name is fine in a different profile
        catalog.createCustomPreset(defaultId, new VoicePreset("Secret", VoiceCategory.CUSTOM));
    }

    @Test
    void favorites() {
        VoicePreset ghost = builtIn("Демон");
        assertTrue(catalog.toggleFavorite(defaultId, ghost.getId()));
        assertTrue(catalog.isFavorite(defaultId, ghost.getId()));
        assertEquals(List.of("Демон"), catalog.search(defaultId, null, null, true).stream().map(VoicePreset::getName).toList());
        assertFalse(catalog.toggleFavorite(defaultId, ghost.getId()));
        assertTrue(catalog.listFavorites(defaultId).isEmpty());
    }

    @Test
    void activePresetSelectionAndEvents() {
        List<String> events = new ArrayList<>();
        core.events().addListener(new AppEventListener() {
            @Override
            public void onActivePresetChanged(long profileId, VoicePreset preset) {
                events.add(preset == null ? "none" : preset.getName());
            }
        });
        VoicePreset mine = catalog.createCustomPreset(defaultId, new VoicePreset("Mine", VoiceCategory.CUSTOM));

        assertTrue(catalog.getActivePreset(defaultId).isEmpty());
        catalog.selectActivePreset(defaultId, mine.getId());
        assertEquals("Mine", catalog.getActivePreset(defaultId).orElseThrow().getName());

        catalog.updateCustomPreset(defaultId, mine.getId(), new VoicePreset("Mine+", VoiceCategory.CUSTOM).withPitch(3));
        catalog.deleteCustomPreset(defaultId, mine.getId());
        assertTrue(catalog.getActivePreset(defaultId).isEmpty());
        assertNull(profiles.getActiveProfile().getActivePresetId());

        catalog.selectActivePreset(defaultId, null);
        assertEquals(List.of("Mine", "Mine+", "none", "none"), events);
    }
}
