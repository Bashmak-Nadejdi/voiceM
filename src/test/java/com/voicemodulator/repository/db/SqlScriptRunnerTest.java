package com.voicemodulator.repository.db;

import com.voicemodulator.exception.DatabaseException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqlScriptRunnerTest {

    @Test
    void splitsStatementsAndStripsComments() {
        List<String> s = SqlScriptRunner.parse("""
                -- header comment
                CREATE TABLE a (x INT); /* block; comment */
                INSERT INTO a VALUES (1);
                """);
        assertEquals(List.of("CREATE TABLE a (x INT)", "INSERT INTO a VALUES (1)"), s);
    }

    @Test
    void semicolonsInsideQuotesDoNotSplit() {
        List<String> s = SqlScriptRunner.parse("SELECT 'a;b', \"c;d\"; SELECT 'it''s; fine';");
        assertEquals(2, s.size());
        assertEquals("SELECT 'a;b', \"c;d\"", s.get(0));
        assertEquals("SELECT 'it''s; fine'", s.get(1));
    }

    @Test
    void commentMarkersInsideStringsAreKept() {
        List<String> s = SqlScriptRunner.parse("INSERT INTO t VALUES ('--not a comment', '/* nor this */');");
        assertEquals(1, s.size());
        assertTrue(s.get(0).contains("'--not a comment'"));
        assertTrue(s.get(0).contains("'/* nor this */'"));
    }

    @Test
    void lastStatementWithoutSemicolonAndBlankInput() {
        assertEquals(List.of("SELECT 1"), SqlScriptRunner.parse("SELECT 1"));
        assertTrue(SqlScriptRunner.parse("  -- only a comment\n ; ;").isEmpty());
    }

    @Test
    void bundledScriptsParse() {
        assertTrue(SqlScriptRunner.parse(SqlScriptRunner.loadResource("db/sqlite/V1__initial_schema.sql")).size() >= 10);
        assertEquals(7, SqlScriptRunner.parse(SqlScriptRunner.loadResource("db/sqlite/seed_default_presets.sql")).size());
        assertEquals(6, SqlScriptRunner.parse(SqlScriptRunner.loadResource("db/sqlite/V3__voice_character.sql")).size());
        assertEquals(10, SqlScriptRunner.parse(SqlScriptRunner.loadResource("db/sqlite/V2__tone_and_modulation_effects.sql")).size());
    }

    @Test
    void missingResourceFails() {
        assertThrows(DatabaseException.class, () -> SqlScriptRunner.loadResource("db/nope.sql"));
    }
}
