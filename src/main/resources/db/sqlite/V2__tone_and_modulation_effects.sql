-- =====================================================================
-- V2: tone and modulation effects for voice presets.
-- Every new parameter defaults to 0 = effect off, so existing presets sound the same.
-- =====================================================================

-- band limit: high-pass below low_cut_hz, low-pass above high_cut_hz
ALTER TABLE voice_presets ADD COLUMN low_cut_hz    REAL NOT NULL DEFAULT 0 CHECK (low_cut_hz BETWEEN 0 AND 5000);
ALTER TABLE voice_presets ADD COLUMN high_cut_hz   REAL NOT NULL DEFAULT 0 CHECK (high_cut_hz BETWEEN 0 AND 20000);

-- ring modulation: metallic / robotic timbre
ALTER TABLE voice_presets ADD COLUMN ring_mod_hz   REAL NOT NULL DEFAULT 0 CHECK (ring_mod_hz BETWEEN 0 AND 2000);
ALTER TABLE voice_presets ADD COLUMN ring_mod_mix  REAL NOT NULL DEFAULT 0 CHECK (ring_mod_mix BETWEEN 0.0 AND 1.0);

-- tremolo: volume wobble
ALTER TABLE voice_presets ADD COLUMN tremolo_hz    REAL NOT NULL DEFAULT 0 CHECK (tremolo_hz BETWEEN 0 AND 20);
ALTER TABLE voice_presets ADD COLUMN tremolo_depth REAL NOT NULL DEFAULT 0 CHECK (tremolo_depth BETWEEN 0.0 AND 1.0);

-- vibrato: pitch wobble
ALTER TABLE voice_presets ADD COLUMN vibrato_hz    REAL NOT NULL DEFAULT 0 CHECK (vibrato_hz BETWEEN 0 AND 15);
ALTER TABLE voice_presets ADD COLUMN vibrato_depth REAL NOT NULL DEFAULT 0 CHECK (vibrato_depth BETWEEN 0.0 AND 1.0);

-- chorus: several voices at once
ALTER TABLE voice_presets ADD COLUMN chorus_mix    REAL NOT NULL DEFAULT 0 CHECK (chorus_mix BETWEEN 0.0 AND 1.0);

-- bitcrush: lo-fi digital degradation
ALTER TABLE voice_presets ADD COLUMN bitcrush      REAL NOT NULL DEFAULT 0 CHECK (bitcrush BETWEEN 0.0 AND 1.0);
