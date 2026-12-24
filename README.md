# Voice Modulator

A Windows desktop application that changes your voice in real time and plays sounds from a soundboard.
Capstone project: Java 25, JavaFX, SQLite, JDBC, Maven.

![Main window](docs/images/03-main-window.png)

## Install

1. Download `VoiceModulator-1.0.0.exe` from [Releases](https://github.com/Bashmak-Nadejdi/voiceM/releases).
2. Run it. Java is included and administrator rights are not needed. The installer is not code-signed, so
   Windows SmartScreen may ask for confirmation ("More info", then "Run anyway").
3. Start **VoiceModulator** from the Start menu and create your account.

The interface is in Russian. See the [user guide](docs/Voice_Modulator_User_Guide.pdf).

## Features

- 26 built-in voices, live effect chain (pitch, formant, robot, reverb and others), voice check recording
- Create, edit, copy, delete, search and filter voice presets; separate profiles
- Soundboard with hotkeys and drag and drop: MP3, WAV, OGG, FLAC, AIFF, AU
- Discord mode through the free VB-CABLE virtual device
- Report "most used sounds" with a profile filter and CSV export
- Backup of the database to a chosen file and restore from it

## Security

| Requirement | Implementation |
|---|---|
| Account on first run, login before anything else | `AuthView`; services start only after login |
| Password storage | PBKDF2-HMAC-SHA256, 600 000 iterations, 16-byte random salt (`PasswordHasher`) |
| Lockout | 5 wrong attempts lock login for 5 minutes; stored in the database, so a restart does not reset it |
| Encrypted columns | `soundboard_items.file_path`, `app_settings.input_device_name`, `app_settings.output_device_name` |
| Encryption | AES-256-GCM with a new random IV per value (`AesGcmFieldCipher`) |
| Key | Derived from the password with a second salt, kept only in memory, wiped on logout |
| SQL | All values are bound through `PreparedStatement` (`JdbcHelper`) |
| Backup | Encrypted columns stay encrypted; a file is checked before it replaces the database |

Limits: a forgotten password cannot be recovered. Names of sounds and presets are not encrypted. The lock
uses the computer's clock and protects the login screen, not a copied database file; there the slow hash is the protection.

## Database

SQLite file `%USERPROFILE%\.voice-modulator\voicemod.db`. Schema changes are numbered scripts in
`src/main/resources/db/sqlite`. The report joins `soundboard_items` with `user_profiles`;
favourites join `voice_presets` with `profile_favorite_presets`.

## Build

Needs JDK 25 and Maven.

```
mvn test                              # tests
mvn javafx:run                        # run from sources
packaging\build.ps1                   # portable folder in dist\
packaging\build.ps1 -Type exe         # installer, needs WiX Toolset 3 on PATH
```

## Structure

| Package | Purpose |
|---|---|
| `ui` | JavaFX windows |
| `security` | account, password hashing, encryption |
| `service` | business rules and validation |
| `repository` | JDBC, migrations, transactions, backup |
| `report` | sound usage report |
| `audio` | microphone, playback and effects |

How AI was used: [AI_LOG.md](AI_LOG.md).