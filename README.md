# SmartMeet（智会通）

Desktop video meeting, live screen/webcam capture, and offline Whisper AI minutes studio built with **Java 11+ / JavaFX 17 / MySQL 8.0 / FFmpeg / faster-whisper**.

## Key Features
- **Authentication & Polymorphic Roles**: Salted SHA-256 credentials with `AbstractUser` polymorphism (`NormalUser` / `VipUser` / `AdminUser`) controlling per-meeting limits, HD capture eligibility, and admin dashboard access.
- **Membership Plans & Dual Countdowns**: Monthly (30d), Quarterly (90d), and Yearly (120d / 365d switchable) simulated recharge with additive renewal calculation, interactive timeline preview, and real-time countdown badges.
- **Hardware Capture & 5-Level Fallback**: Single-process FFmpeg DirectShow pipeline producing MP4, 16kHz WAV, and live MJPEG webcam PiP (draggable corner snap, selfie mirror, 3 view modes, 3 camera looks), live PCM audio waveform meter, one-click timestamped bookmarks, and graceful fallback when devices are unavailable.
- **Offline Whisper Transcription & AI Insights**: Pluggable `TranscriptionStrategy` supporting local `faster-whisper` offline transcription and OpenAI-compatible APIs; structured AI insight extraction (executive summary, interactive action items, decision timeline, keyword frequency), multi-keyword search highlighting, XSS-safe interactive HTML briefing export, and Markdown/TXT export.
- **History Playback, Command Palette & Admin Dashboard**: Local MP4/WAV playback and re-transcription, `Ctrl+K` global command palette with live OOP runtime inspector, and admin KPI dashboard with custom Canvas charts.

## Architecture Highlights
- Layered architecture (UI / Media & AI Services / Core Business Services / DAO & Persistence) with zero SQL in views.
- Design patterns: Polymorphism (`AbstractUser`), Factory (`UserFactory`, `TranscriptionFactory`), Template Method (`BaseDao<T>` + `RowMapper<T>`), Strategy (`TranscriptionStrategy`), and Singleton (`AppConfig`, `DataSourceManager`, `SessionContext`).

## Quick Start
1. Check environment prerequisites:
   ```powershell
   .\scripts\setup_env.ps1
   ```
2. Configure database & Whisper settings:
   ```powershell
   Copy-Item config\config.properties.example config\config.properties
   ```
   Edit `config/config.properties` with your local MySQL 8.0 credentials and FFmpeg/Python paths.
3. Initialize MySQL schema:
   ```powershell
   mysql -u root -p < sql\init_schema.sql
   ```
4. Run automated tests (H2 MySQL-compatibility mode, zero external DB required):
   ```powershell
   .\mvnw.cmd test
   ```
5. Launch the desktop app:
   ```powershell
   .\mvnw.cmd javafx:run
   ```
   Demo accounts seeded automatically when empty: `demo / 123456` and `admin / 123456`.

## Project Layout
```
src/main/java/com/smartmeet/
  config/   AppConfig, HikariCP DataSourceManager
  model/    AbstractUser hierarchy, MeetingRecord, MeetingMinutes, Orders
  dao/      BaseDao template & MySQL repositories
  service/  Auth, Membership, Meeting, Minutes, analysis/, hardware/, transcription/
  ui/       JavaFX 17 views, custom frameless chrome, Canvas charts, motion engine
src/test/   JUnit 5 automated test suite (23 tests across 6 classes)
sql/        init_schema.sql
scripts/    whisper_transcribe.py, setup_env.ps1, start-smartmeet.ps1
docs/       brand_showcase.html & vector icon assets
```
