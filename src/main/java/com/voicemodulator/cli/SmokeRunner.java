package com.voicemodulator.cli;

import ch.qos.logback.classic.Level;
import com.voicemodulator.VoiceModulatorCore;
import com.voicemodulator.audio.AudioDeviceInfo;
import com.voicemodulator.audio.PlaybackHandle;
import com.voicemodulator.audio.dsp.PresetEffectMapper;
import com.voicemodulator.config.AppConfig;
import com.voicemodulator.model.AppSettings;
import com.voicemodulator.model.SoundboardItem;
import com.voicemodulator.model.UserProfile;
import com.voicemodulator.model.VoiceCategory;
import com.voicemodulator.model.VoicePreset;
import com.voicemodulator.repository.db.SchemaInitializer;
import com.voicemodulator.service.AudioService;
import com.voicemodulator.service.ProfileService;
import com.voicemodulator.service.SoundboardService;
import com.voicemodulator.service.VoiceCatalogService;
import org.slf4j.LoggerFactory;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Console smoke test of the whole core (no UI). Each step prints OK/FAIL;
 * the exit code is the number of failed steps.
 * <pre>
 *   mvn -q compile exec:java                                 # silent run on a throwaway database
 *   mvn -q compile exec:java -Dexec.args="--play"            # also play a short, quiet test tone
 *   mvn -q compile exec:java -Dexec.args="--voice 10 --preset \"Гелиевый робот\""   # live voice changer for 10 s
 * </pre>
 * Everything it creates is removed afterwards, so {@code --db} can point at a real database.
 */
public final class SmokeRunner {

    private int failures;
    private int steps;

    private final Options options;

    private SmokeRunner(Options options) {
        this.options = options;
    }

    public static void main(String[] args) {
        Options opts;
        try {
            opts = Options.parse(args);
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.err.println();
            Options.printUsage();
            System.exit(2);
            return;
        }
        if (opts.help) {
            Options.printUsage();
            return;
        }
        if (!opts.verbose) {
            ((ch.qos.logback.classic.Logger) LoggerFactory.getLogger("com.voicemodulator")).setLevel(Level.WARN);
        }
        int failed = new SmokeRunner(opts).run();
        System.exit(Math.min(failed, 100));
    }

    private int run() {
        Path work;
        try {
            work = Files.createTempDirectory("voicemod-smoke");
        } catch (IOException e) {
            System.err.println("Cannot create temp directory: " + e);
            return 1;
        }
        AppConfig config = buildConfig(work);
        header("Voice Modulator core — smoke test");
        System.out.println("  Database: " + config.dbUrl() + (options.dbPath == null ? "  (throwaway)" : ""));

        try (VoiceModulatorCore core = VoiceModulatorCore.start(config)) {
            checkDatabase(core);
            checkProfiles(core.profiles());
            checkPresets(core.voiceCatalog(), core.profiles());
            checkSoundboard(core, work);
            checkDevices(core.audio());
            if (options.voiceSeconds > 0) {
                runVoiceChanger(core);
            }
        } catch (RuntimeException e) {
            fail("Unexpected error", e);
        } finally {
            deleteQuietly(work);
        }

        header("Result");
        System.out.printf(Locale.ROOT, "  %d steps, %d failed -> %s%n", steps, failures,
                failures == 0 ? "ALL OK" : "FAILURES");
        return failures;
    }

    // ---- steps ----

    private void checkDatabase(VoiceModulatorCore core) {
        header("1. Database initialization");
        step("Schema migrated", () -> {
            int v = new SchemaInitializer(core.database().connections(), false).currentVersion();
            require(v == SchemaInitializer.latestVersion(), "schema version " + v);
            return "schema version " + v;
        });
        step("Built-in presets seeded", () -> {
            long n = core.database().presets().countBuiltIn();
            require(n > 0, "no built-in presets");
            return n + " built-in presets";
        });
        step("Active profile bootstrapped", () -> "'" + core.profiles().getActiveProfile().getName() + "'");
    }

    private void checkProfiles(ProfileService profiles) {
        header("2. Profiles & settings (CRUD)");
        long originalActive = profiles.getActiveProfile().getId();
        String name = "Smoke " + System.nanoTime();
        UserProfile[] created = new UserProfile[1];
        try {
            step("Create profile", () -> {
                created[0] = profiles.createProfile(name);
                return "id=" + created[0].getId() + " '" + created[0].getName() + "'";
            });
            if (created[0] == null) {
                return;
            }
            long id = created[0].getId();
            step("Rename profile", () -> {
                String renamed = profiles.renameProfile(id, name + " (renamed)").getName();
                require(profiles.getProfile(id).getName().equals(renamed), "rename not persisted");
                return "'" + renamed + "'";
            });
            step("Reject duplicate name", () -> {
                expectFailure(() -> profiles.createProfile(name.toUpperCase(Locale.ROOT) + " (RENAMED)"));
                return "DuplicateEntityException as expected";
            });
            step("Update & read settings", () -> {
                AppSettings s = profiles.getSettings(id);
                s.setMasterVolume(0.6);
                s.setPushToTalkHotkey("ctrl + alt + p");
                profiles.updateSettings(s);
                AppSettings back = profiles.getSettings(id);
                require(back.getMasterVolume() == 0.6, "volume not persisted");
                return "volume=" + back.getMasterVolume() + ", push-to-talk=" + back.getPushToTalkHotkey();
            });
            step("Reject invalid settings", () -> {
                AppSettings s = profiles.getSettings(id);
                s.setBufferSize(1000);
                expectFailure(() -> profiles.updateSettings(s));
                return "ValidationException as expected";
            });
            step("Switch active profile", () -> {
                profiles.switchProfile(id);
                require(profiles.getActiveProfile().getId() == id, "not active");
                profiles.switchProfile(originalActive);
                return "switched there and back";
            });
        } finally {
            if (created[0] != null) {
                step("Delete profile", () -> {
                    profiles.deleteProfile(created[0].getId());
                    return "deleted id=" + created[0].getId();
                });
            }
        }
    }

    private void checkPresets(VoiceCatalogService catalog, ProfileService profiles) {
        header("3. Voice presets");
        long pid = profiles.getActiveProfile().getId();
        Long originalPreset = profiles.getActiveProfile().getActivePresetId();
        step("Catalog by category", () -> {
            Map<VoiceCategory, Long> counts = new TreeMap<>();
            catalog.listAvailable(pid).forEach(p -> counts.merge(p.getCategory(), 1L, Long::sum));
            return counts.toString();
        });
        step("Search 'робот'", () -> {
            List<String> names = catalog.search(pid, "робот", null, false).stream().map(VoicePreset::getName).toList();
            require(!names.isEmpty(), "no results");
            return names.toString();
        });
        VoicePreset[] custom = new VoicePreset[1];
        try {
            step("Create custom preset", () -> {
                custom[0] = catalog.createCustomPreset(pid,
                        new VoicePreset("Smoke " + System.nanoTime(), VoiceCategory.CUSTOM).withPitch(-4).withReverb(0.3));
                return "'" + custom[0].getName() + "' -> "
                        + PresetEffectMapper.withDefaults().buildChain(custom[0], 44_100f).name();
            });
            if (custom[0] == null) {
                return;
            }
            long cid = custom[0].getId();
            step("Edit custom preset", () -> {
                VoicePreset changes = catalog.getPreset(pid, cid);
                changes.setPitchSemitones(6);
                changes.setDistortion(0.2);
                VoicePreset updated = catalog.updateCustomPreset(pid, cid, changes);
                return PresetEffectMapper.withDefaults().buildChain(updated, 44_100f).name();
            });
            step("Built-in presets are read-only", () -> {
                VoicePreset robot = catalog.search(pid, "робот", null, false).get(0);
                expectFailure(() -> catalog.updateCustomPreset(pid, robot.getId(), robot));
                return "OperationNotAllowedException as expected";
            });
            step("Favorites", () -> {
                require(catalog.toggleFavorite(pid, cid), "not added");
                require(catalog.search(pid, null, null, true).stream().anyMatch(p -> p.getId() == cid), "not listed");
                require(!catalog.toggleFavorite(pid, cid), "not removed");
                return "added, listed, removed";
            });
            step("Select active preset", () -> {
                catalog.selectActivePreset(pid, cid);
                require(catalog.getActivePreset(pid).map(VoicePreset::getId).orElse(-1L) == cid, "not active");
                return "'" + catalog.getActivePreset(pid).orElseThrow().getName() + "'";
            });
        } finally {
            if (custom[0] != null) {
                step("Delete custom preset", () -> {
                    catalog.deleteCustomPreset(pid, custom[0].getId());
                    catalog.selectActivePreset(pid, originalPreset);
                    return "deleted, active preset restored";
                });
            }
        }
    }

    private void checkSoundboard(VoiceModulatorCore core, Path work) {
        header("4. Soundboard");
        SoundboardService sb = core.soundboard();
        long pid = core.profiles().getActiveProfile().getId();
        Path tone = work.resolve("smoke-tone.wav");
        SoundboardItem[] items = new SoundboardItem[2];
        try {
            step("Generate test WAV", () -> {
                writeTone(tone);
                return tone.getFileName() + " (" + Files.size(tone) + " bytes)";
            });
            step("Add sounds", () -> {
                items[0] = sb.addSound(pid, "Smoke beep", tone.toString(), freeHotkey(sb, pid), 0.5);
                items[1] = sb.addSound(pid, null, tone.toString(), null, 1.0);
                return "'" + items[0].getName() + "' [" + items[0].getHotkey() + "], '" + items[1].getName() + "'";
            });
            if (items[0] == null || items[1] == null) {
                return;
            }
            step("Find by hotkey (any spelling)", () -> {
                String lower = items[0].getHotkey().toLowerCase(Locale.ROOT).replace("+", " + ");
                require(sb.findByHotkey(pid, lower).isPresent(), "not found via '" + lower + "'");
                return "'" + lower + "' -> '" + items[0].getName() + "'";
            });
            step("Reject duplicate hotkey", () -> {
                expectFailure(() -> sb.assignHotkey(items[1].getId(), items[0].getHotkey()));
                return "DuplicateEntityException as expected";
            });
            step(options.play ? "Play sound (audible)" : "Play count tracking", () -> {
                if (options.play) {
                    PlaybackHandle h = core.audio().playSound(items[0].getId());
                    require(h.await(Duration.ofSeconds(5)), "playback did not finish");
                    require(!h.completion().isCompletedExceptionally(), "playback failed");
                } else {
                    sb.recordPlay(items[0].getId());
                }
                int count = sb.getSound(items[0].getId()).getPlayCount();
                require(count == 1, "play count " + count);
                return "play count = " + count + (options.play ? "" : " (use --play to hear it)");
            });
        } finally {
            if (items[0] != null || items[1] != null) {
                step("Remove sounds", () -> {
                    int removed = 0;
                    for (SoundboardItem item : items) {
                        if (item != null) {
                            sb.removeSound(item.getId());
                            removed++;
                        }
                    }
                    require(sb.listSounds(pid).stream().noneMatch(i -> i.getName().startsWith("Smoke")
                            || i.getName().equals("smoke-tone")), "leftovers found");
                    return removed + " removed";
                });
            }
        }
    }

    private void checkDevices(AudioService audio) {
        header("5. Audio devices");
        step("Input devices", () -> describeDevices(audio.listInputDevices()));
        step("Output devices", () -> describeDevices(audio.listOutputDevices()));
    }

    private void runVoiceChanger(VoiceModulatorCore core) {
        header("6. Live voice changer");
        System.out.println("  !! Use headphones, or you will hear feedback from your speakers.");
        long pid = core.profiles().getActiveProfile().getId();
        Long originalPreset = core.profiles().getActiveProfile().getActivePresetId();
        try {
            step("Select preset '" + options.preset + "'", () -> {
                VoicePreset p = core.voiceCatalog().listAvailable(pid).stream()
                        .filter(x -> x.getName().equalsIgnoreCase(options.preset)).findFirst()
                        .orElseThrow(() -> new IllegalStateException("no preset named '" + options.preset + "'"));
                core.audio().selectPreset(p.getId());
                return PresetEffectMapper.withDefaults().buildChain(p, 44_100f).name();
            });
            step("Run for " + options.voiceSeconds + " s", () -> {
                float[] maxIn = {0};
                core.audio().setLevelListener((in, out) -> maxIn[0] = Math.max(maxIn[0], in));
                core.audio().startVoiceChanger();
                System.out.println("  ... speak into the microphone now");
                Thread.sleep(options.voiceSeconds * 1000L);
                core.audio().stopVoiceChanger();
                return String.format(Locale.ROOT, "peak input level %.2f%s", maxIn[0],
                        maxIn[0] < 0.01 ? " (silence — is the microphone muted?)" : "");
            });
        } finally {
            core.voiceCatalog().selectActivePreset(pid, originalPreset);
        }
    }

    // ---- helpers ----

    @FunctionalInterface
    private interface Step {
        String run() throws Exception;
    }

    private void step(String title, Step body) {
        steps++;
        try {
            String detail = body.run();
            System.out.printf("  [ OK ] %-34s %s%n", title, detail == null ? "" : detail);
        } catch (Exception e) {
            fail(title, e);
        }
    }

    private void fail(String title, Throwable e) {
        failures++;
        System.out.printf("  [FAIL] %-34s %s: %s%n", title, e.getClass().getSimpleName(), e.getMessage());
        if (options.verbose) {
            e.printStackTrace(System.out);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }

    private static void expectFailure(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException expected) {
            return;
        }
        throw new IllegalStateException("expected the operation to be rejected");
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("== " + title + " ==");
    }

    private static String describeDevices(List<AudioDeviceInfo> devices) {
        if (devices.isEmpty()) {
            return "none found";
        }
        StringBuilder sb = new StringBuilder(devices.size() + " found");
        for (AudioDeviceInfo d : devices) {
            sb.append(System.lineSeparator()).append("           - ").append(d.name());
        }
        return sb.toString();
    }

    /** A hotkey not used by the (possibly real) database, so the smoke test never clashes with user data. */
    private static String freeHotkey(SoundboardService sb, long profileId) {
        for (int f = 24; f >= 13; f--) {
            String candidate = "CTRL+ALT+SHIFT+F" + f;
            if (sb.findByHotkey(profileId, candidate).isEmpty()) {
                return candidate;
            }
        }
        return null;
    }

    private static void writeTone(Path file) throws IOException {
        float rate = 44_100f;
        int n = (int) (rate * 0.4);
        byte[] data = new byte[n * 2];
        for (int i = 0; i < n; i++) {
            double env = Math.min(1.0, Math.min(i, n - i) / (rate * 0.02)); // 20 ms fade in/out, no clicks
            short s = (short) (Math.sin(2 * Math.PI * 660 * i / rate) * 0.15 * env * Short.MAX_VALUE);
            data[2 * i] = (byte) s;
            data[2 * i + 1] = (byte) (s >> 8);
        }
        AudioFormat format = new AudioFormat(rate, 16, 1, true, false);
        try (AudioInputStream in = new AudioInputStream(new ByteArrayInputStream(data), format, n)) {
            AudioSystem.write(in, AudioFileFormat.Type.WAVE, file.toFile());
        }
    }

    private AppConfig buildConfig(Path work) {
        Properties p = new Properties();
        Path db = options.dbPath != null ? Path.of(options.dbPath) : work.resolve("smoke.db");
        p.setProperty(AppConfig.KEY_DB_URL, "jdbc:sqlite:" + db.toAbsolutePath());
        return AppConfig.of(p);
    }

    private static void deleteQuietly(Path dir) {
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // best effort
                }
            });
        } catch (IOException ignored) {
            // best effort
        }
    }

    // ---- command line ----

    private static final class Options {
        boolean help;
        boolean verbose;
        boolean play;
        int voiceSeconds;
        String preset = "Гелиевый робот";
        String dbPath;

        static Options parse(String[] args) {
            Options o = new Options();
            for (int i = 0; i < args.length; i++) {
                switch (args[i]) {
                    case "-h", "--help" -> o.help = true;
                    case "-v", "--verbose" -> o.verbose = true;
                    case "--play" -> o.play = true;
                    case "--voice" -> o.voiceSeconds = parseSeconds(value(args, ++i, "--voice"));
                    case "--preset" -> o.preset = value(args, ++i, "--preset");
                    case "--db" -> o.dbPath = value(args, ++i, "--db");
                    default -> throw new IllegalArgumentException("Unknown option: " + args[i]);
                }
            }
            return o;
        }

        private static String value(String[] args, int i, String option) {
            if (i >= args.length) {
                throw new IllegalArgumentException(option + " needs a value");
            }
            return args[i];
        }

        private static int parseSeconds(String s) {
            try {
                int v = Integer.parseInt(s);
                if (v < 1 || v > 600) {
                    throw new NumberFormatException();
                }
                return v;
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("--voice expects seconds between 1 and 600, got '" + s + "'");
            }
        }

        static void printUsage() {
            System.out.println("""
                    Usage: SmokeRunner [options]
                      --play            play a short quiet test tone through the soundboard
                      --voice <sec>     run the live voice changer (default mic -> default output); use headphones!
                      --preset <name>   preset for --voice (default: Гелиевый робот)
                      --db <file>       use this SQLite file instead of a throwaway one (test data is cleaned up)
                      -v, --verbose     show logs and stack traces
                      -h, --help        this help
                    """);
        }
    }
}
