package com.voicemodulator.report;

import com.voicemodulator.model.SoundboardItem;
import com.voicemodulator.model.UserProfile;
import com.voicemodulator.repository.Database;
import com.voicemodulator.repository.db.JdbcHelper;
import com.voicemodulator.testutil.TestSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportServiceTest {

    @TempDir
    Path dir;

    @Test
    void joinsProfilesAndSortsByPlays() {
        Database db = TestSupport.openDatabase(dir);
        long games = db.profiles().save(new UserProfile("Игры")).getId();
        long work = db.profiles().save(new UserProfile("Работа")).getId();
        long horn = db.soundboard().save(new SoundboardItem(games, "Horn", "horn.wav")).getId();
        long bell = db.soundboard().save(new SoundboardItem(work, "Bell", "bell.wav")).getId();
        db.soundboard().save(new SoundboardItem(games, "Unused", "unused.wav"));
        db.soundboard().incrementPlayCount(horn, Instant.now());
        db.soundboard().incrementPlayCount(bell, Instant.now());
        db.soundboard().incrementPlayCount(bell, Instant.now());

        ReportService reports = new ReportService(new SoundUsageRepository(new JdbcHelper(db.connections())));
        List<SoundUsage> all = reports.soundUsage(null);
        assertEquals(List.of("Bell", "Horn", "Unused"), all.stream().map(SoundUsage::sound).toList());
        assertEquals("Работа", all.get(0).profile());
        assertEquals(3, ReportService.totalPlays(all));
        assertEquals(List.of("Horn", "Unused"),
                reports.soundUsage(games).stream().map(SoundUsage::sound).toList());
    }

    @Test
    void csvIsQuotedAndSafeForExcel() throws Exception {
        Path file = dir.resolve("report.csv");
        ReportService.exportCsv(List.of(new SoundUsage("P;1", "=HYPERLINK(\"x\")", null, 7, null)), file);
        String csv = Files.readString(file);
        assertTrue(csv.startsWith("\uFEFFПрофиль;"));
        assertTrue(csv.contains("\"P;1\";\"'=HYPERLINK(\"\"x\"\")\";;7;"), csv);
        assertTrue(csv.contains("Всего;;;7;"));
    }
}