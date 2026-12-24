-- =====================================================================
-- Voice Modulator: initial schema (SQLite dialect)
-- Timestamps are stored as INTEGER epoch milliseconds (UTC).
-- Booleans are stored as INTEGER 0/1.
-- Scripts for other databases live in db/<dialect>/ with the same version numbers.
-- =====================================================================

-- ---------------------------------------------------------------------
-- Profiles
-- active_preset_id points to voice_presets, which is created below:
-- SQLite resolves foreign keys at DML time, so the order is fine.
-- ---------------------------------------------------------------------
CREATE TABLE user_profiles (
    id               INTEGER PRIMARY KEY AUTOINCREMENT,
    name             TEXT    NOT NULL,
    is_active        INTEGER NOT NULL DEFAULT 0 CHECK (is_active IN (0, 1)),
    active_preset_id INTEGER REFERENCES voice_presets (id) ON DELETE SET NULL,
    created_at       INTEGER NOT NULL,
    updated_at       INTEGER NOT NULL
);

CREATE UNIQUE INDEX ux_user_profiles_name ON user_profiles (name COLLATE NOCASE);

-- At most one active profile (partial unique index).
CREATE UNIQUE INDEX ux_user_profiles_single_active ON user_profiles (is_active) WHERE is_active = 1;

CREATE INDEX ix_user_profiles_active_preset ON user_profiles (active_preset_id);

-- ---------------------------------------------------------------------
-- Per-profile settings (1:1 with user_profiles)
-- ---------------------------------------------------------------------
CREATE TABLE app_settings (
    profile_id            INTEGER PRIMARY KEY REFERENCES user_profiles (id) ON DELETE CASCADE,
    input_device_name     TEXT,
    output_device_name    TEXT,
    master_volume         REAL    NOT NULL DEFAULT 1.0 CHECK (master_volume BETWEEN 0.0 AND 1.0),
    soundboard_volume     REAL    NOT NULL DEFAULT 1.0 CHECK (soundboard_volume BETWEEN 0.0 AND 1.0),
    voice_changer_enabled INTEGER NOT NULL DEFAULT 1 CHECK (voice_changer_enabled IN (0, 1)),
    monitor_enabled       INTEGER NOT NULL DEFAULT 0 CHECK (monitor_enabled IN (0, 1)),
    sample_rate           REAL    NOT NULL DEFAULT 44100 CHECK (sample_rate > 0),
    buffer_size           INTEGER NOT NULL DEFAULT 1024 CHECK (buffer_size > 0),
    push_to_talk_hotkey   TEXT
);

-- ---------------------------------------------------------------------
-- Voice presets: built-in (owner NULL) or custom (owned by a profile)
-- ---------------------------------------------------------------------
CREATE TABLE voice_presets (
    id               INTEGER PRIMARY KEY AUTOINCREMENT,
    name             TEXT    NOT NULL,
    description      TEXT,
    category         TEXT    NOT NULL,
    pitch_semitones  REAL    NOT NULL DEFAULT 0 CHECK (pitch_semitones BETWEEN -24 AND 24),
    gain_db          REAL    NOT NULL DEFAULT 0 CHECK (gain_db BETWEEN -30 AND 30),
    delay_ms         INTEGER NOT NULL DEFAULT 0 CHECK (delay_ms BETWEEN 0 AND 2000),
    delay_feedback   REAL    NOT NULL DEFAULT 0 CHECK (delay_feedback BETWEEN 0.0 AND 0.95),
    delay_mix        REAL    NOT NULL DEFAULT 0 CHECK (delay_mix BETWEEN 0.0 AND 1.0),
    reverb_mix       REAL    NOT NULL DEFAULT 0 CHECK (reverb_mix BETWEEN 0.0 AND 1.0),
    distortion       REAL    NOT NULL DEFAULT 0 CHECK (distortion BETWEEN 0.0 AND 1.0),
    is_built_in      INTEGER NOT NULL DEFAULT 0 CHECK (is_built_in IN (0, 1)),
    owner_profile_id INTEGER REFERENCES user_profiles (id) ON DELETE CASCADE,
    created_at       INTEGER NOT NULL DEFAULT (CAST(strftime('%s', 'now') AS INTEGER) * 1000),
    updated_at       INTEGER NOT NULL DEFAULT (CAST(strftime('%s', 'now') AS INTEGER) * 1000),
    -- built-in presets have no owner, custom presets always have one
    CHECK ((is_built_in = 1 AND owner_profile_id IS NULL)
        OR (is_built_in = 0 AND owner_profile_id IS NOT NULL))
);

-- Names are unique among built-ins and unique within one owner's custom presets.
CREATE UNIQUE INDEX ux_voice_presets_builtin_name
    ON voice_presets (name COLLATE NOCASE) WHERE owner_profile_id IS NULL;
CREATE UNIQUE INDEX ux_voice_presets_owner_name
    ON voice_presets (owner_profile_id, name COLLATE NOCASE) WHERE owner_profile_id IS NOT NULL;

CREATE INDEX ix_voice_presets_category ON voice_presets (category);
CREATE INDEX ix_voice_presets_owner ON voice_presets (owner_profile_id);

-- ---------------------------------------------------------------------
-- Favorites (many-to-many: profile <-> preset)
-- ---------------------------------------------------------------------
CREATE TABLE profile_favorite_presets (
    profile_id INTEGER NOT NULL REFERENCES user_profiles (id) ON DELETE CASCADE,
    preset_id  INTEGER NOT NULL REFERENCES voice_presets (id) ON DELETE CASCADE,
    created_at INTEGER NOT NULL,
    PRIMARY KEY (profile_id, preset_id)
);

CREATE INDEX ix_profile_favorite_presets_preset ON profile_favorite_presets (preset_id);

-- ---------------------------------------------------------------------
-- Soundboard
-- ---------------------------------------------------------------------
CREATE TABLE soundboard_items (
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    profile_id     INTEGER NOT NULL REFERENCES user_profiles (id) ON DELETE CASCADE,
    name           TEXT    NOT NULL,
    file_path      TEXT    NOT NULL,
    hotkey         TEXT,
    volume         REAL    NOT NULL DEFAULT 1.0 CHECK (volume BETWEEN 0.0 AND 1.0),
    play_count     INTEGER NOT NULL DEFAULT 0 CHECK (play_count >= 0),
    last_played_at INTEGER,
    sort_order     INTEGER NOT NULL DEFAULT 0,
    created_at     INTEGER NOT NULL
);

CREATE INDEX ix_soundboard_items_profile_order ON soundboard_items (profile_id, sort_order);

-- A hotkey can be bound to only one sound per profile.
CREATE UNIQUE INDEX ux_soundboard_items_profile_hotkey
    ON soundboard_items (profile_id, hotkey COLLATE NOCASE) WHERE hotkey IS NOT NULL;
