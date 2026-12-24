-- =====================================================================
-- Local account that protects this database (one per file).
-- The password itself is never stored: only a salted PBKDF2 hash.
-- key_salt is a second, independent salt used to derive the AES key that
-- encrypts soundboard_items.file_path and app_settings.*_device_name.
-- =====================================================================
CREATE TABLE account (
    id              INTEGER PRIMARY KEY CHECK (id = 1),
    username        TEXT    NOT NULL,
    password_hash   BLOB    NOT NULL,
    hash_salt       BLOB    NOT NULL,
    key_salt        BLOB    NOT NULL,
    iterations      INTEGER NOT NULL CHECK (iterations > 0),
    failed_attempts INTEGER NOT NULL DEFAULT 0 CHECK (failed_attempts >= 0),
    locked_until    INTEGER,
    created_at      INTEGER NOT NULL
);