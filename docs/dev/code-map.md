# Code Map

Quick guide to finding key classes and packages in **jdmx**.

---

## 10-Second Quick Finder

| Goal | Primary Class(es) |
| :--- | :--- |
| **Show Timeline:** Transport, Spacebar, Play/Pause/Stop | `de.exit.jdmx.ui.timeline.TimelineMainView` |
| **Show Timeline:** Waveform, grid, playhead, clip drag | `de.exit.jdmx.ui.timeline.TimelineGridView` |
| **Show Timeline:** Tracks, mute, add/rename track | `TimelineTrackHeaderBox` & `TimelineService` |
| **Audio Playback:** MP3/WAV playback, volume, seeking | `de.exit.jdmx.service.AudioPlaybackService` |
| **Audio Analysis:** Waveform peak calculation | `de.exit.jdmx.service.AudioAnalysisService` |
| **Art-Net Output:** UDP DMX packets (Port 6454) | `ArtNetSender` & `ArtNetPacketBuilder` |
| **DMX Universe:** 512-channel buffer, HTP/LTP, 16-bit Pan/Tilt | `de.exit.jdmx.core.dmx.DmxUniverse` |
| **Stage View (Tab 1):** 2D U-truss, beams, moving heads | `StageCanvasView` & `StageFixtureNode` |
| **Control Dock (Tab 1):** Color wheel, XY-pad, intensity | `de.exit.jdmx.ui.stage.DeviceControlDock` |
| **LightDesk (Tab 2):** 512-channel fader console | `LightDeskWorkspaceView` & `CanvasDeskView` |
| **Header & Tabs:** Grand Master, Blackout, navigation | `HeaderBar` & `MainWindow` |
| **Fixture Library:** QLC+ (`.qxf`) & GDTF (`.gdtf`) | `FixtureLibraryService` & `FixturePatchDialog` |
| **Project Storage:** H2 persistence & show files | `de.exit.jdmx.service.ProjectStorageService` |
| **Updates:** Maven/GitHub version check & updater | `UpdateService` & `AboutUpdateDialog` |
| **Icons:** Colored Lucide SVG vector icons | `de.exit.jdmx.ui.icon.LucideIcon` |

---

## Core Packages

- **`de.exit.jdmx`** — Application entry points (`JdmxApplication`, `Main`).
- **`de.exit.jdmx.core.*`** — DMX engine, Art-Net protocol, fixture parsers (`QxfParser`, `GdtfParser`), logging, and models.
- **`de.exit.jdmx.service`** — Thread-safe business logic services.
- **`de.exit.jdmx.ui.*`** — Pure JavaFX views and controls (timeline, stage, desk, icons).
