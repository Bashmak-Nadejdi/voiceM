# AI log

Tool: Claude (Anthropic), working as a coding agent in the Claude app. The code, tests and documents in this
repository were written by Claude at the author's request. The author set the goals, chose the design direction
and tested the application on their own computer.

This repository was created on 24 December 2026. Earlier work was not tracked in git, so it is a single
baseline commit; its history was not recreated.

## Before the repository (December 2026)

| Request | Result |
|---|---|
| Desktop voice changer | Audio engine, effects, presets, soundboard, SQLite storage, JavaFX interface |
| Install it on the laptop as a normal Windows program | jpackage build and shortcuts |
| Make the design strict and minimal | "Graphite" theme instead of the neon one |
| Microphone was too quiet | Automatic gain (`AutoGain`) |
| Soundboard should accept MP3 | MP3, OGG and FLAC support, drag and drop |

## 24 December 2026: capstone requirements

| Task | What was done | How it was checked |
|---|---|---|
| Compare with the assignment | Missing: login, encryption, backup, report, installer | Reading the code, existing tests passed |
| Account and lockout | `AuthService`, `PasswordHasher`, migration V5 | `AuthServiceTest`, including restart while locked |
| Encryption | `AesGcmFieldCipher`; old plain values are encrypted when the account is created | Tests search the database file for the plain text |
| Backup and restore | `BackupService` with checks and a safety copy | `BackupServiceTest` with damaged, foreign and newer files |
| Report | JOIN query, table, CSV export | `ReportServiceTest` |
| Interface | Login screen, account menu, report window | `UiTour` drives the real windows and takes the screenshots |
| Installer | jpackage and WiX 3 | Packaged application started on a temporary database |

## Problems found on the way

- An old test expected schema version 4 and failed after migration V5. It now compares with the latest version.
- SQLite keeps old values in free pages after an UPDATE, so encrypting alone left readable paths in the file.
  The database is now rewritten with `VACUUM`, and a test covers it.
- Three animation timers kept using the services after logout. They are now stopped first.
- `jpackage` was not on PATH, so the build script finds it through the JDK folder.
- The desktop shortcut still opened the old build without login. It now points to the new one.