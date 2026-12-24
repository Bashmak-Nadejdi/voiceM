-- =====================================================================
-- V4: extra voices and a failing line, for the "Базовые" voices.
-- Every new parameter defaults to 0 = effect off, so existing presets sound the same.
-- =====================================================================

-- harmony: one or two copies of the voice shifted by these intervals (0 = no such voice)
ALTER TABLE voice_presets ADD COLUMN harmony_1_semitones REAL NOT NULL DEFAULT 0 CHECK (harmony_1_semitones BETWEEN -24 AND 24);
ALTER TABLE voice_presets ADD COLUMN harmony_2_semitones REAL NOT NULL DEFAULT 0 CHECK (harmony_2_semitones BETWEEN -24 AND 24);
ALTER TABLE voice_presets ADD COLUMN harmony_mix         REAL NOT NULL DEFAULT 0 CHECK (harmony_mix BETWEEN 0.0 AND 1.0);

-- flanger: sweeping very short delay ("jet plane")
ALTER TABLE voice_presets ADD COLUMN flanger_hz          REAL NOT NULL DEFAULT 0 CHECK (flanger_hz BETWEEN 0 AND 5);
ALTER TABLE voice_presets ADD COLUMN flanger_mix         REAL NOT NULL DEFAULT 0 CHECK (flanger_mix BETWEEN 0.0 AND 1.0);

-- failing line: random gaps and noise under the voice
ALTER TABLE voice_presets ADD COLUMN dropout             REAL NOT NULL DEFAULT 0 CHECK (dropout BETWEEN 0.0 AND 1.0);
ALTER TABLE voice_presets ADD COLUMN hiss                REAL NOT NULL DEFAULT 0 CHECK (hiss BETWEEN 0.0 AND 1.0);
