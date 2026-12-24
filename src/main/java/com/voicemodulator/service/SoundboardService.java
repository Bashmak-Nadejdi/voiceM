package com.voicemodulator.service;

import com.voicemodulator.exception.DuplicateEntityException;
import com.voicemodulator.exception.EntityNotFoundException;
import com.voicemodulator.exception.ValidationException;
import com.voicemodulator.model.SoundboardItem;
import com.voicemodulator.repository.AppSettingsRepository;
import com.voicemodulator.repository.SoundboardRepository;
import com.voicemodulator.repository.TransactionManager;
import com.voicemodulator.repository.UserProfileRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Soundboard management: adding sounds, hotkeys, volume, ordering and play statistics.
 * Actual audio playback lives in the audio layer, which calls {@link #recordPlay}.
 */
public class SoundboardService {

    private static final Logger log = LoggerFactory.getLogger(SoundboardService.class);

    /** Formats decodable by the Java Sound API without extra libraries. */
    public static final Set<String> SUPPORTED_EXTENSIONS = Set.of("wav", "wave", "mp3", "ogg", "oga", "flac",
            "aif", "aiff", "aifc", "au", "snd");

    /** Human-readable list of supported formats for messages and file dialogs. */
    public static final String SUPPORTED_FORMATS_TEXT = "MP3, WAV, OGG, FLAC, AIFF, AU";

    /** Whether the file name has a supported audio extension. */
    public static boolean isSupportedFile(String fileName) {
        int dot = fileName == null ? -1 : fileName.lastIndexOf('.');
        return dot >= 0 && SUPPORTED_EXTENSIONS.contains(fileName.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    private final SoundboardRepository repo;
    private final UserProfileRepository profiles;
    private final AppSettingsRepository settings;
    private final TransactionManager tx;
    private final Clock clock;

    public SoundboardService(SoundboardRepository repo, UserProfileRepository profiles,
                             AppSettingsRepository settings, TransactionManager tx) {
        this(repo, profiles, settings, tx, Clock.systemUTC());
    }

    public SoundboardService(SoundboardRepository repo, UserProfileRepository profiles,
                             AppSettingsRepository settings, TransactionManager tx, Clock clock) {
        this.repo = repo;
        this.profiles = profiles;
        this.settings = settings;
        this.tx = tx;
        this.clock = clock;
    }

    // ---- queries ----

    public List<SoundboardItem> listSounds(long profileId) {
        requireProfile(profileId);
        return repo.findByProfile(profileId);
    }

    public SoundboardItem getSound(long id) {
        return repo.findById(id).orElseThrow(() -> new EntityNotFoundException("SoundboardItem", id));
    }

    /** Looks up by hotkey in any spelling ("ctrl+1" finds "CTRL+1"). */
    public Optional<SoundboardItem> findByHotkey(long profileId, String rawHotkey) {
        String hotkey = Hotkeys.normalize(rawHotkey);
        return hotkey == null ? Optional.empty() : repo.findByHotkey(profileId, hotkey);
    }

    public List<SoundboardItem> mostPlayed(long profileId, int limit) {
        if (limit <= 0) {
            throw new ValidationException("Limit must be positive");
        }
        return repo.findMostPlayed(profileId, limit);
    }

    // ---- commands ----

    /**
     * Adds a sound at the end of the profile's soundboard.
     *
     * @param name    display name; if blank, derived from the file name
     * @param hotkey  optional hotkey (any spelling; stored normalized)
     * @param volume  0.0 .. 1.0
     */
    public SoundboardItem addSound(long profileId, String name, String filePath, String hotkey, double volume) {
        Path file = checkSoundFile(filePath);
        String displayName = InputValidator.requireName(
                name == null || name.isBlank() ? baseName(file) : name,
                "Sound name", InputValidator.MAX_SOUND_NAME);
        InputValidator.checkVolume(volume, "Volume");
        String normalizedHotkey = Hotkeys.normalize(hotkey);

        SoundboardItem saved = tx.inTransaction(() -> {
            requireProfile(profileId);
            ensureHotkeyFree(profileId, normalizedHotkey, null);
            SoundboardItem item = new SoundboardItem(profileId, displayName, file.toString());
            item.setHotkey(normalizedHotkey);
            item.setVolume(volume);
            item.setSortOrder(repo.nextSortOrder(profileId));
            return repo.save(item);
        });
        log.info("Added sound '{}' (id={}) to profile {}", saved.getName(), saved.getId(), profileId);
        return saved;
    }

    public SoundboardItem renameSound(long id, String name) {
        String value = InputValidator.requireName(name, "Sound name", InputValidator.MAX_SOUND_NAME);
        return tx.inTransaction(() -> {
            SoundboardItem item = getSound(id);
            item.setName(value);
            return repo.save(item);
        });
    }

    public SoundboardItem changeFile(long id, String filePath) {
        Path file = checkSoundFile(filePath);
        return tx.inTransaction(() -> {
            SoundboardItem item = getSound(id);
            item.setFilePath(file.toString());
            return repo.save(item);
        });
    }

    public SoundboardItem setVolume(long id, double volume) {
        InputValidator.checkVolume(volume, "Volume");
        return tx.inTransaction(() -> {
            SoundboardItem item = getSound(id);
            item.setVolume(volume);
            return repo.save(item);
        });
    }

    /**
     * Binds a hotkey to the sound, or clears it when {@code hotkey} is null/blank.
     *
     * @throws DuplicateEntityException if another sound of the profile or push-to-talk uses it
     */
    public SoundboardItem assignHotkey(long id, String hotkey) {
        String normalized = Hotkeys.normalize(hotkey);
        return tx.inTransaction(() -> {
            SoundboardItem item = getSound(id);
            ensureHotkeyFree(item.getProfileId(), normalized, id);
            item.setHotkey(normalized);
            return repo.save(item);
        });
    }

    public void removeSound(long id) {
        if (!repo.deleteById(id)) {
            throw new EntityNotFoundException("SoundboardItem", id);
        }
        log.info("Removed sound {}", id);
    }

    /**
     * Reorders the soundboard. {@code orderedIds} must contain exactly the profile's sound ids.
     */
    public List<SoundboardItem> reorder(long profileId, List<Long> orderedIds) {
        return tx.inTransaction(() -> {
            List<SoundboardItem> current = listSounds(profileId);
            Set<Long> expected = new HashSet<>();
            current.forEach(i -> expected.add(i.getId()));
            Set<Long> given = new HashSet<>(orderedIds);
            if (given.size() != orderedIds.size() || !given.equals(expected)) {
                throw new ValidationException("Reorder must list each of the profile's " + expected.size()
                        + " sounds exactly once");
            }
            for (int i = 0; i < orderedIds.size(); i++) {
                repo.updateSortOrder(orderedIds.get(i), i);
            }
            return repo.findByProfile(profileId);
        });
    }

    /** Increments the play counter (called by the audio layer when playback starts). */
    public SoundboardItem recordPlay(long id) {
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MILLIS);
        if (!repo.incrementPlayCount(id, now)) {
            throw new EntityNotFoundException("SoundboardItem", id);
        }
        return getSound(id);
    }

    // ---- validation helpers ----

    /**
     * Validates that the path points to an existing, readable file with a supported extension.
     *
     * @return the absolute, normalized path
     */
    public static Path checkSoundFile(String filePath) {
        if (filePath == null || filePath.isBlank()) {
            throw new ValidationException("Sound file path must not be blank");
        }
        Path path;
        try {
            path = Path.of(filePath.strip()).toAbsolutePath().normalize();
        } catch (InvalidPathException e) {
            throw new ValidationException("Invalid file path: " + filePath);
        }
        String ext = extension(path);
        if (!SUPPORTED_EXTENSIONS.contains(ext)) {
            throw new ValidationException("Формат «." + ext + "» не поддерживается. Подходят: "
                    + SUPPORTED_FORMATS_TEXT + ". Файлы M4A/AAC/WMA сначала сконвертируйте в MP3.");
        }
        if (!Files.isRegularFile(path) || !Files.isReadable(path)) {
            throw new ValidationException("Sound file not found or not readable: " + path);
        }
        return path;
    }

    private void ensureHotkeyFree(long profileId, String hotkey, Long exceptItemId) {
        if (hotkey == null) {
            return;
        }
        repo.findByHotkey(profileId, hotkey)
                .filter(other -> !other.getId().equals(exceptItemId))
                .ifPresent(other -> {
                    throw new DuplicateEntityException("Hotkey " + hotkey + " is already bound to sound '"
                            + other.getName() + "'");
                });
        settings.findByProfileId(profileId)
                .filter(s -> hotkey.equals(s.getPushToTalkHotkey()))
                .ifPresent(s -> {
                    throw new DuplicateEntityException("Hotkey " + hotkey + " is already used for push-to-talk");
                });
    }

    private void requireProfile(long profileId) {
        if (profiles.findById(profileId).isEmpty()) {
            throw new EntityNotFoundException("UserProfile", profileId);
        }
    }

    private static String extension(Path path) {
        String file = path.getFileName() == null ? "" : path.getFileName().toString();
        int dot = file.lastIndexOf('.');
        return dot < 0 ? "" : file.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String baseName(Path path) {
        String file = path.getFileName().toString();
        int dot = file.lastIndexOf('.');
        String base = dot > 0 ? file.substring(0, dot) : file;
        return base.length() > InputValidator.MAX_SOUND_NAME ? base.substring(0, InputValidator.MAX_SOUND_NAME) : base;
    }
}
