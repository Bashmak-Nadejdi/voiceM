package com.voicemodulator.report;

import java.time.Instant;

/** One line of the sound usage report. */
public record SoundUsage(String profile, String sound, String hotkey, int plays, Instant lastPlayed) {
}