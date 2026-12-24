package com.voicemodulator.report;

import com.voicemodulator.exception.VoiceModException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Report "most used sounds": data for the screen and export to CSV. */
public final class ReportService {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final SoundUsageRepository repo;

    public ReportService(SoundUsageRepository repo) {
        this.repo = repo;
    }

    /** @param profileId a profile, or {@code null} for all profiles */
    public List<SoundUsage> soundUsage(Long profileId) {
        return profileId == null ? repo.findAll() : repo.findByProfile(profileId);
    }

    public static int totalPlays(List<SoundUsage> rows) {
        return rows.stream().mapToInt(SoundUsage::plays).sum();
    }

    public static String formatTime(SoundUsage row) {
        return row.lastPlayed() == null ? "" : TIME.format(row.lastPlayed().atZone(ZoneId.systemDefault()));
    }

    /** Writes the rows as CSV that Excel opens correctly (UTF-8 with BOM, semicolons). */
    public static void exportCsv(List<SoundUsage> rows, Path target) {
        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("Профиль;Звук;Горячая клавиша;Проигрываний;Последний раз\r\n");
        for (SoundUsage r : rows) {
            csv.append(cell(r.profile())).append(';')
                    .append(cell(r.sound())).append(';')
                    .append(cell(r.hotkey())).append(';')
                    .append(r.plays()).append(';')
                    .append(cell(formatTime(r))).append("\r\n");
        }
        csv.append("Всего;;;").append(totalPlays(rows)).append(";\r\n");
        try {
            Files.writeString(target, csv, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new VoiceModException("Не удалось записать файл " + target, e);
        }
    }

    /** Quotes a cell; a leading = + - @ gets an apostrophe so Excel does not run the text as a formula. */
    static String cell(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        String v = "=+-@\t\r".indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
        return '"' + v.replace("\"", "\"\"") + '"';
    }
}