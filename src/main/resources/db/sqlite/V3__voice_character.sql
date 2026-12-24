-- =====================================================================
-- V3: voice character.
-- formant_semitones is the timbre ("head size") in semitones, independent of pitch.
-- Until now a pitch shift moved the timbre along with it, so existing presets get
-- formant = pitch and keep sounding exactly as before.
-- =====================================================================

ALTER TABLE voice_presets ADD COLUMN formant_semitones REAL NOT NULL DEFAULT 0 CHECK (formant_semitones BETWEEN -12 AND 12);
ALTER TABLE voice_presets ADD COLUMN whisper           REAL NOT NULL DEFAULT 0 CHECK (whisper BETWEEN 0.0 AND 1.0);
ALTER TABLE voice_presets ADD COLUMN robot             REAL NOT NULL DEFAULT 0 CHECK (robot BETWEEN 0.0 AND 1.0);
ALTER TABLE voice_presets ADD COLUMN pitch_jump        REAL NOT NULL DEFAULT 0 CHECK (pitch_jump BETWEEN 0 AND 12);
ALTER TABLE voice_presets ADD COLUMN stutter           REAL NOT NULL DEFAULT 0 CHECK (stutter BETWEEN 0.0 AND 1.0);

UPDATE voice_presets SET formant_semitones = MAX(-12, MIN(12, pitch_semitones));
