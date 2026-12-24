package com.voicemodulator.service;

import com.voicemodulator.exception.DuplicateEntityException;
import com.voicemodulator.exception.EntityNotFoundException;
import com.voicemodulator.exception.OperationNotAllowedException;
import com.voicemodulator.model.UserProfile;
import com.voicemodulator.model.VoiceCategory;
import com.voicemodulator.model.VoicePreset;
import com.voicemodulator.repository.PresetSearchCriteria;
import com.voicemodulator.repository.TransactionManager;
import com.voicemodulator.repository.UserProfileRepository;
import com.voicemodulator.repository.VoicePresetRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Voice catalog: browsing, search, favorites, custom presets and the active preset.
 * <p>
 * Visibility rule: a profile sees all built-in presets plus its own custom presets.
 * Another profile's custom preset behaves as if it did not exist ({@link EntityNotFoundException}).
 * Built-in presets are read-only; to tweak one, {@link #duplicatePreset duplicate} it.
 */
public class VoiceCatalogService {

    private static final Logger log = LoggerFactory.getLogger(VoiceCatalogService.class);

    private final VoicePresetRepository presets;
    private final UserProfileRepository profiles;
    private final TransactionManager tx;
    private final AppEvents events;

    public VoiceCatalogService(VoicePresetRepository presets, UserProfileRepository profiles,
                               TransactionManager tx, AppEvents events) {
        this.presets = presets;
        this.profiles = profiles;
        this.tx = tx;
        this.events = events;
    }

    // ---- browsing ----

    public List<VoicePreset> listAvailable(long profileId) {
        requireProfile(profileId);
        return presets.findAvailableFor(profileId);
    }

    public List<VoicePreset> listCustom(long profileId) {
        requireProfile(profileId);
        return presets.findByOwner(profileId);
    }

    /**
     * @param text          optional case-insensitive substring of name/description
     * @param category      optional category filter
     * @param favoritesOnly restrict to the profile's favorites
     */
    public List<VoicePreset> search(long profileId, String text, VoiceCategory category, boolean favoritesOnly) {
        requireProfile(profileId);
        return presets.search(PresetSearchCriteria.forProfile(profileId)
                .withText(text)
                .withCategory(category)
                .favoritesOnly(favoritesOnly));
    }

    /** @throws EntityNotFoundException if the preset doesn't exist or isn't visible to the profile */
    public VoicePreset getPreset(long profileId, long presetId) {
        VoicePreset p = presets.findById(presetId)
                .orElseThrow(() -> new EntityNotFoundException("VoicePreset", presetId));
        if (!isVisibleTo(p, profileId)) {
            throw new EntityNotFoundException("VoicePreset", presetId);
        }
        return p;
    }

    // ---- custom presets ----

    /**
     * Creates a custom preset owned by the profile from the given draft
     * (its id, built-in flag and owner are ignored).
     */
    public VoicePreset createCustomPreset(long profileId, VoicePreset draft) {
        Objects.requireNonNull(draft, "draft");
        VoicePreset p = copyParameters(draft, new VoicePreset());
        p.setName(draft.getName() == null ? null : draft.getName().strip());
        p.setBuiltIn(false);
        p.setOwnerProfileId(profileId);
        if (p.getCategory() == null) {
            p.setCategory(VoiceCategory.CUSTOM);
        }
        InputValidator.checkPreset(p);
        VoicePreset saved = tx.inTransaction(() -> {
            requireProfile(profileId);
            ensureNameFree(profileId, p.getName(), null);
            return presets.save(p);
        });
        log.info("Created custom preset '{}' (id={}) for profile {}", saved.getName(), saved.getId(), profileId);
        return saved;
    }

    /**
     * Updates name, description, category and all effect parameters of a custom preset.
     * If it is the profile's active preset, listeners are notified so the audio chain updates live.
     */
    public VoicePreset updateCustomPreset(long profileId, long presetId, VoicePreset changes) {
        Objects.requireNonNull(changes, "changes");
        VoicePreset updated = tx.inTransaction(() -> {
            VoicePreset existing = requireEditable(profileId, presetId);
            copyParameters(changes, existing);
            existing.setName(changes.getName() == null ? null : changes.getName().strip());
            if (existing.getCategory() == null) {
                existing.setCategory(VoiceCategory.CUSTOM);
            }
            InputValidator.checkPreset(existing);
            ensureNameFree(profileId, existing.getName(), presetId);
            return presets.save(existing);
        });
        if (isActivePreset(profileId, presetId)) {
            events.fireActivePresetChanged(profileId, updated);
        }
        return updated;
    }

    public void deleteCustomPreset(long profileId, long presetId) {
        boolean wasActive = isActivePreset(profileId, presetId);
        tx.runInTransaction(() -> {
            requireEditable(profileId, presetId);
            presets.deleteById(presetId); // FK: favorites cascade, active_preset_id -> NULL
        });
        log.info("Deleted custom preset {} of profile {}", presetId, profileId);
        if (wasActive) {
            events.fireActivePresetChanged(profileId, null);
        }
    }

    /**
     * Copies any visible preset (built-in or custom) into a new custom preset.
     *
     * @param newName desired name, or {@code null} to derive "Name (copy)", "Name (copy 2)", ...
     */
    public VoicePreset duplicatePreset(long profileId, long presetId, String newName) {
        VoicePreset source = getPreset(profileId, presetId);
        String name = newName == null || newName.isBlank()
                ? uniqueCopyName(profileId, source.getName())
                : newName;
        VoicePreset copy = source.copyAsCustom(name, profileId);
        copy.setCategory(source.getCategory());
        return createCustomPreset(profileId, copy);
    }

    // ---- favorites ----

    public boolean addFavorite(long profileId, long presetId) {
        getPreset(profileId, presetId);
        return presets.addFavorite(profileId, presetId);
    }

    public boolean removeFavorite(long profileId, long presetId) {
        return presets.removeFavorite(profileId, presetId);
    }

    /** @return the new state: true if the preset is now a favorite */
    public boolean toggleFavorite(long profileId, long presetId) {
        return tx.inTransaction(() -> {
            if (presets.isFavorite(profileId, presetId)) {
                presets.removeFavorite(profileId, presetId);
                return false;
            }
            addFavorite(profileId, presetId);
            return true;
        });
    }

    public boolean isFavorite(long profileId, long presetId) {
        return presets.isFavorite(profileId, presetId);
    }

    public List<VoicePreset> listFavorites(long profileId) {
        requireProfile(profileId);
        return presets.findFavorites(profileId);
    }

    public Set<Long> favoriteIds(long profileId) {
        return presets.findFavoriteIds(profileId);
    }

    // ---- active preset ----

    /**
     * Selects the preset the voice changer should use for this profile.
     *
     * @param presetId preset id, or {@code null} for a clean (unprocessed) voice
     */
    public Optional<VoicePreset> selectActivePreset(long profileId, Long presetId) {
        VoicePreset preset = presetId == null ? null : getPreset(profileId, presetId);
        requireProfile(profileId);
        profiles.updateActivePreset(profileId, presetId);
        log.info("Profile {} active preset -> {}", profileId, preset == null ? "none" : preset.getName());
        events.fireActivePresetChanged(profileId, preset);
        return Optional.ofNullable(preset);
    }

    public Optional<VoicePreset> getActivePreset(long profileId) {
        UserProfile p = requireProfile(profileId);
        if (p.getActivePresetId() == null) {
            return Optional.empty();
        }
        return presets.findById(p.getActivePresetId()).filter(preset -> isVisibleTo(preset, profileId));
    }

    // ---- helpers ----

    private UserProfile requireProfile(long profileId) {
        return profiles.findById(profileId).orElseThrow(() -> new EntityNotFoundException("UserProfile", profileId));
    }

    private VoicePreset requireEditable(long profileId, long presetId) {
        VoicePreset p = getPreset(profileId, presetId);
        if (p.isBuiltIn()) {
            throw new OperationNotAllowedException("Built-in preset '" + p.getName()
                    + "' is read-only; duplicate it to make changes");
        }
        return p;
    }

    private boolean isActivePreset(long profileId, long presetId) {
        return profiles.findById(profileId)
                .map(p -> Objects.equals(p.getActivePresetId(), presetId))
                .orElse(false);
    }

    private static boolean isVisibleTo(VoicePreset p, long profileId) {
        return p.isBuiltIn() || Objects.equals(p.getOwnerProfileId(), profileId);
    }

    /** A custom name must not repeat another visible preset's name (built-in or own), case-insensitively. */
    private void ensureNameFree(long profileId, String name, Long exceptId) {
        boolean taken = presets.findAvailableFor(profileId).stream()
                .anyMatch(p -> p.getName().equalsIgnoreCase(name) && !p.getId().equals(exceptId));
        if (taken) {
            throw new DuplicateEntityException("A preset named '" + name + "' already exists");
        }
    }

    private String uniqueCopyName(long profileId, String base) {
        List<VoicePreset> visible = presets.findAvailableFor(profileId);
        String root = base.length() > InputValidator.MAX_PRESET_NAME - 12
                ? base.substring(0, InputValidator.MAX_PRESET_NAME - 12)
                : base;
        for (int n = 1; ; n++) {
            String candidate = n == 1 ? root + " (copy)" : root + " (copy " + n + ")";
            if (visible.stream().noneMatch(p -> p.getName().equalsIgnoreCase(candidate))) {
                return candidate;
            }
        }
    }

    /** Copies description, category and effect parameters (not identity/ownership). */
    private static VoicePreset copyParameters(VoicePreset from, VoicePreset to) {
        to.setDescription(from.getDescription());
        to.setCategory(from.getCategory());
        to.setPitchSemitones(from.getPitchSemitones());
        to.setGainDb(from.getGainDb());
        to.setDelayMs(from.getDelayMs());
        to.setDelayFeedback(from.getDelayFeedback());
        to.setDelayMix(from.getDelayMix());
        to.setReverbMix(from.getReverbMix());
        to.setDistortion(from.getDistortion());
        to.setLowCutHz(from.getLowCutHz());
        to.setHighCutHz(from.getHighCutHz());
        to.setRingModHz(from.getRingModHz());
        to.setRingModMix(from.getRingModMix());
        to.setTremoloHz(from.getTremoloHz());
        to.setTremoloDepth(from.getTremoloDepth());
        to.setVibratoHz(from.getVibratoHz());
        to.setVibratoDepth(from.getVibratoDepth());
        to.setChorusMix(from.getChorusMix());
        to.setBitcrush(from.getBitcrush());
        to.setFormantSemitones(from.getFormantSemitones());
        to.setWhisper(from.getWhisper());
        to.setRobot(from.getRobot());
        to.setPitchJump(from.getPitchJump());
        to.setStutter(from.getStutter());
        to.setHarmony1Semitones(from.getHarmony1Semitones());
        to.setHarmony2Semitones(from.getHarmony2Semitones());
        to.setHarmonyMix(from.getHarmonyMix());
        to.setFlangerHz(from.getFlangerHz());
        to.setFlangerMix(from.getFlangerMix());
        to.setDropout(from.getDropout());
        to.setHiss(from.getHiss());
        return to;
    }
}
