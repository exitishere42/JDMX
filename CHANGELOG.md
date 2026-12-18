# Changelog

All notable changes to the JDMX project will be documented in this file.
The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [0.41.0-SNAPSHOT] - unreleased

### Added
- Ongoing development for the next release cycle.

---

## [0.40.0] - 2026-12-18

### Added
- **Master Tap-Tempo & Beat Clock (`TempoService`)**: Added global master BPM control (`30–300` BPM) with smoothed tap interval calculation, beat clock synchronization for synced chasers (`ChaserDefinition.syncToMasterTempo`), and `.jdmx` project persistence (`masterBpm`).
- **Header Tap-Tempo Button & Right-Click Numpad (`TempoNumpadPopup`)**: Added a compact BPM button in the top header bar matching the DMX rate badge, with optional live beat-border pulse (`Live` toggle, off by default) and a right-click numpad popup (`T1`, `T2`, `Live`, `0–9`, `C`, `OK`).
- **Regional Dialects (Badisch & Schwäbisch)**: Added full `bd` and `swg` localization bundles alongside `de`, `en`, and `ru`.

### Changed
- **Unified Studio Dark UI Standard**: Harmonized corner radii (`4px`) across buttons, dropdowns, popups, and matrix pads, and aligned `DeskFixtureBarView` and dialog controls to neutral dark surfaces (`#121212`–`#2E2E2E`).
- **Dead Code & Dependency Cleanup**: Removed unused legacy UI views (`LightDeskFixtureCard`, `DeskFixtureListView`, `DmxMatrixView`, `DmxChannelCell`, `InputDockView`, `OutputDockView`), deprecated `default.jdmx` methods, and unused Maven dependencies (`javafx-media`, `h2`, `HikariCP`, `mockito-junit-jupiter`).

---

## [0.39.0] - 2026-12-02

### Added
- **Live Stage Fixture Icon Synchronization**: Added real-time DMX buffer synchronization (`FixtureVisualState` & `DmxService.computeVisualState`) with coalesced UI updates so all 2D stage fixture icons and the active control dock reflect changes from LightDesk faders, scenes, chasers, live matrix, timeline, blackout, and external MIDI/Art-Net inputs.
- **Built-in QXF Fixture Profiles**: Bundled QXF profiles for `Cameo FLAT PRO 7`, `EUROLIGHT DMX-Gigastrobe`, `INVOLIGHT COBPAR65T`, `COBPAR70WH`, `COBPAR90T/BK`, and `COBPAR100W`, plus automatic discovery of `~/QLC+/Fixtures`.
- **Live Matrix Drag & Drop, Momentary Flash & MIDI Learn**: Added drag-and-drop assignment of scenes/chasers/cuelists onto matrix slots with dynamic grid expansion, momentary flash trigger mode, and a MIDI Learn context menu with hover submenu and MIDI hold triggers.
- **Timeline Clip Delete Context Menu & Full Persistence**: Added right-click clip deletion keeping source scenes/audio intact, complete `.jdmx` timeline serialization (`TimelineDataDto`, `TimelineTrackDto`), and automatic waveform recovery.

---

## [0.38.0] - 2026-11-29

### Added
- **Timestamp-Based Update Resolution**: Enhanced updater logic to evaluate exact build and publish timestamps, ensuring instantaneous detection of continuous builds even within identical version intervals.
- **In-App Build Timestamp Indicators**: Explicit display of compilation and distribution timestamps for both installed and remote builds in the update dialog.
- **Maven Artifact Changelog Distribution**: Automated publishing and deployment of `changelog.md` as an attached Maven artifact to `maven.root1.de`.
- **In-App Changelog Viewer**: Dynamic fetching and native Markdown rendering of release and development snapshot notes directly within the JDMX update dialog.
- **Enhanced Snapshot Resolution**: Dynamic querying of artifact-level metadata on `maven.root1.de/snapshots` to automatically discover the latest snapshot cycles.

---

## [0.37.0] - 2026-11-29

### Added
- **Maven Repository Integration**: Full deployment and distribution support for public Maven repository (`https://maven.root1.de`).
- **In-App Maven Updater**: Dynamic querying and resolution of latest releases and development snapshots via standardized `maven-metadata.xml` parsing with graceful GitHub fallback.
- **Windows One-Liner Installer**: Rapid PowerShell installer via `irm https://raw.githubusercontent.com/exitishere42/JDMX/main/install.ps1 | iex`.
- **Linux One-Liner Installer**: Updated curl installer for latest releases via `curl -fsSL https://raw.githubusercontent.com/exitishere42/JDMX/main/install.sh | bash`.
- **Dual-Channel Update Selection**: In-app switching between stable Releases and rolling development Snapshots.

---

## [0.36.0] - 2026-11-28

### Added
- **Continuous Deployment Pipeline**: Automated rolling snapshot deployment via GitHub Actions and one-click update scripts.
- **Multi-Track Audio Engine**: Millisecond-accurate audio playback and live timeline synchronisation.
- **Dynamic Hardware Discovery**: Real-time hot-plug detection for JMS USB2DMX PRO adapters and USB MIDI controllers.
