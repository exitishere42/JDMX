# Changelog

All notable changes to the JDMX project will be documented in this file.
The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [0.39.0-SNAPSHOT] - unreleased

### Added
- **Timeline Clip Delete Context Menu**: Added a context menu action "Löschen" (with Lucide `trash-2` red vector icon) when right-clicking on any scene or audio clip in the timeline.
- **Safe Timeline-Only Deletion**: Deleting clips removes them strictly from the timeline representation while keeping source scenes in `SceneService` and audio files in `importedSongs` / Project Explorer completely intact.
- **Context-Aware Visibility**: The delete button is exclusively displayed when right-clicking directly on a clip, remaining hidden when right-clicking into empty timeline grid space.
- **Full Show-Timeline Persistence**: Added complete `.jdmx` project serialization (`TimelineDataDto`, `TimelineTrackDto`) for imported audio songs, active song reference, grid snap settings, all tracks, mute/solo states, heights, clip start times/durations, scene clips, and custom clip colors.
- **Automatic Waveform Recovery & Auto-Save**: Existing audio files are automatically re-analyzed asynchronously when opening a `.jdmx` project, and any timeline changes trigger automatic background saving.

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
