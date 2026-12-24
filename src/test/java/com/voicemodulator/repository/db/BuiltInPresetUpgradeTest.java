package com.voicemodulator.repository.db;

import com.voicemodulator.model.VoicePreset;
import com.voicemodulator.repository.Database;
import com.voicemodulator.testutil.TestSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Databases created by older versions get the new columns and the current built-in catalog. */
class BuiltInPresetUpgradeTest {

    private static final int CATALOG_SIZE = 26;

    @TempDir
    Path dir;

    @Test
    void v1DatabaseIsMigratedAndBuiltInsAreRefreshedInPlace() {
        // a database as version 1 of the app left it: a built-in that is still shipped,
        // one that is not any more, and a user's own pitch-shifted preset
        ConnectionManager old = new ConnectionManager("jdbc:sqlite:" + dir.resolve("test.db"), null, null);
        old.withConnection(c -> {
            SqlScriptRunner.runResource(c, "db/sqlite/V1__initial_schema.sql");
            try (Statement st = c.createStatement()) {
                st.execute("CREATE TABLE schema_version (version INTEGER PRIMARY KEY, script TEXT NOT NULL, "
                        + "applied_at INTEGER NOT NULL)");
                st.execute("INSERT INTO schema_version VALUES (1, 'V1__initial_schema.sql', 0)");
                st.execute("INSERT INTO voice_presets (id, name, description, category, delay_ms, delay_feedback, "
                        + "delay_mix, distortion, is_built_in) VALUES (42, 'Пират', 'old text', 'ROBOTIC', 12, 0.7, "
                        + "0.5, 0.3, 1)");
                st.execute("INSERT INTO voice_presets (id, name, category, pitch_semitones, is_built_in) "
                        + "VALUES (43, 'Deep Voice', 'HUMAN', -5, 1)");
                st.execute("INSERT INTO user_profiles (id, name, created_at, updated_at) VALUES (1, 'me', 0, 0)");
                st.execute("INSERT INTO voice_presets (id, name, category, pitch_semitones, is_built_in, "
                        + "owner_profile_id) VALUES (44, 'My squeak', 'CUSTOM', 7, 0, 1)");
            }
            return null;
        });

        Database db = TestSupport.openDatabase(dir);

        assertEquals(SchemaInitializer.latestVersion(), new SchemaInitializer(db.connections(), false).currentVersion());
        assertEquals(CATALOG_SIZE, db.presets().countBuiltIn(), "missing built-ins are added, retired ones removed");
        VoicePreset robot = db.presets().findById(42).orElseThrow();
        assertEquals("Пират", robot.getName(), "existing built-in keeps its id (profiles may point at it)");
        assertEquals("Йо-хо-хо, хриплый пират", robot.getDescription());
        assertEquals(-4.0, robot.getPitchSemitones());
        assertEquals(0.15, robot.getDistortion());
        assertEquals(0, robot.getDelayMs());
        assertTrue(db.presets().findById(43).isEmpty(), "retired built-in is gone");

        VoicePreset mine = db.presets().findById(44).orElseThrow();
        assertEquals(7, mine.getPitchSemitones());
        assertEquals(7, mine.getFormantSemitones(), "old custom presets keep their sound: timbre follows pitch");
    }

    @Test
    void changedOrDeletedBuiltInsAreRestoredOnNextStart() {
        Database db = TestSupport.openDatabase(dir);
        JdbcHelper jdbc = new JdbcHelper(db.connections());
        jdbc.update("UPDATE voice_presets SET hiss = 0, high_cut_hz = 0 WHERE name = 'Плохая связь'");
        jdbc.update("DELETE FROM voice_presets WHERE name = 'Хор бурундуков'");

        Database again = TestSupport.openDatabase(dir);

        assertEquals(CATALOG_SIZE, again.presets().countBuiltIn());
        VoicePreset walkie = again.presets().findBuiltIn().stream()
                .filter(p -> p.getName().equals("Плохая связь")).findFirst().orElseThrow();
        assertEquals(0.2, walkie.getHiss());
        assertEquals(3400, walkie.getHighCutHz());
        assertTrue(again.presets().findBuiltIn().stream().anyMatch(p -> p.getName().equals("Хор бурундуков")));
    }
}
