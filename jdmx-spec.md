# Spezifikation: jdmx (Java DMX Controller)

> **Verbindliche Master-Spezifikation (Ist-Stand & Zielarchitektur)**  
> Aktuelle Version: **`0.40.0-SNAPSHOT`** (Java 21 LTS, OpenJFX `21.0.5`, Apache Maven).  
> Konzipiert für den Vereins- und Showbetrieb (z. B. Karnevalsverein) mit statischem Bühnenlicht, Strobe und Moving Lights.  
> Vereint Bedienkonzepte aus **QLC+** (LightDesk Fader-Pult & `.qxf`-Bibliothek), **DMXControl 3** (Device Control Dock) und **FL Studio / Daslight** (Timeline-Playlist & Explorer).

---

## 1. Vision & System-Architektur

- **Ziel:** Ein performantes, modulares DMX-512 Lichtsteuerungs-System als plattformübergreifende Desktop-Anwendung (Windows & Linux) auf Basis von **Java 21 LTS** und **OpenJFX 21**.
- **Architektur-Grundsatz (Reines MVC):**
  - **Core & Service-Schicht (`de.exit.jdmx.core` / `de.exit.jdmx.service`):** DMX-Puffer (4 Universen à 512 Kanäle), 40 Hz Frame-Loop, 16-Bit Pan/Tilt-Auflösung, Szenen-Fades, Chaser-Engine, Matrix-Zustände, Multitrack-Audio-Wiedergabe, Wellenformanalyse, QXF/GDTF-Parsing, Hardware-Erkennung, MIDI-In, Undo/Redo, Persistenz, Update- und Support-Service laufen entkoppelt von der UI.
  - **JavaFX UI-Schicht (`de.exit.jdmx.ui`):** Visualisiert den Systemzustand über Observable Properties / Callbacks (`Platform.runLater()`) und leitet Benutzeraktionen an die Services weiter.
- **Persistenz & Konfiguration (Jackson JSON):**
  - **Projektdateien (`.jdmx`):** `ProjectStorageService` serialisiert `ProjectData` (`CURRENT_VERSION = "1.0"`) über Jackson (`ObjectMapper` mit `JavaTimeModule`) inkl. Universen (`UniverseDataDto`), gepatchter Geräte (`FixtureDataDto`), Gruppen (`GroupDataDto`), Szenen (`SceneDataDto`), Chaser (`ChaserDataDto`), Matrix-Belegung (`MatrixButtonDataDto`), Timeline (`TimelineDataDto`) und eingebetteten Projekt-Einstellungen (`SettingsDataDto`).
  - **Globale Einstellungen (`settings.json`):** `SettingsService` speichert Sprache, UI-Skalierung, Vollbild-Start, Schließbestätigung, Auto-Save-Intervall, Standard-Projektverzeichnis, Update-Kanal, Support-Konfiguration und Tastenkürzel (im Dev-Modus unter `./projects/settings.json`, sonst `%APPDATA%/jdmx/settings.json` bzw. `~/.config/jdmx/settings.json`). Beim Anlegen eines neuen Projekts bleiben die aktiven Einstellungen erhalten.
  - **Undo / Redo (`UndoRedoService`):** Memento-Muster mit unveränderlichen `ProjectData`-Snapshots (`DEFAULT_MAX_HISTORY = 50`) und Duplikat-Filter.
- **DMX- & Hardware-Anbindung:**
  - **DMX-Output:** `DmxService` taktet über `ScheduledExecutorService` (`"Dmx-FrameLoop-40Hz"`, 25 ms Intervall) und sendet aktive Universen per `ArtNetSender` / `ArtNetPacketBuilder` (Art-Net 4 UDP, Port `6454`, 530-Byte `OpOutput`-Paket, Broadcast/Unicast).
  - **USB-DMX-Erkennung:** `HardwareDiscoveryService` erkennt serielle USB-DMX-Adapter über `jSerialComm` (FTDI/Enttec/JMS) sowie `jusb2dmx` (`Ftdi232Device`) und bietet einen Test-Signal-Check in der UI. *(Hinweis: Echte serielle DMX-Frame-Ausgabe und Art-Net-In sind als Ausbauziel vorgesehen).*
  - **MIDI-Input:** `MidiInputService` (`javax.sound.midi`) erkennt physische MIDI-Controller, liefert einen Live-Signal-Monitor und unterstützt **MIDI Learn** (Note On/Off & Control Change) für die Button Matrix.
  - **Audio-Engine:** `AudioAnalysisService` (WAV + MP3 via JLayer mit 3-Band-Frequenztrennung) und `AudioPlaybackService` (parallele Multitrack-Wiedergabe via `SourceDataLine` / `Clip` mit Hardware-Clock-Synchronisation).

---

## 2. All-in-One Kopfzeile (`HeaderBar`) & Aktions-Menü

Die gesamte globale Navigation, Projektsteuerung und Live-Kontrolle liegt in einer kompakten Kopfzeile (`de.exit.jdmx.ui.HeaderBar`):

```text
┌─────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────┐
│ [ jdmx ] [↶] [↷] │ [Stage & Fixtures] [LightDesk] [Button Matrix] [Show-Timeline] [I/O Patch] │ [Status] [BLACKOUT] [120] 40 DMX/s [■] │
└─────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────────┘
```

### 2.1 Elemente von links nach rechts
1. **Brand-Button (`[ jdmx ]`):**
   - Randloser Button mit `lightbulb`-Icon (`#FEDC94`) und Schriftzug `jdmx`.
   - Öffnet beim Klick das skalierte Popup **`BrandActionMenu`**:
     - `Neues Projekt` (`file-plus`) — setzt das Projekt zurück (mit Sicherheitsabfrage bei ungespeicherten Änderungen).
     - `Projekt öffnen` (`folder-open`) — nativer `FileChooser` (`*.jdmx`).
     - `Speichern` (`save`) — speichert direkt in die aktive `.jdmx`-Datei (oder öffnet „Speichern unter...“).
     - `Speichern unter...` (`file-pen`) — nativer `FileChooser` (`*.jdmx`).
     - Kompakte 2-Spalten-Zeile: `Rückgängig` (`undo-2`) | `Wiederholen` (`redo-2`).
     - `Einstellungen` (`settings`) → `SettingsDialog`.
     - `Updates` (`arrow-up-circle`) → `AboutUpdateDialog`.
     - `Support` (`life-buoy`) → `SupportDialog`.
     - `Vollbild` (`maximize`) → schaltet randlosen Vollbildmodus um.
2. **Undo / Redo-Buttons (`btnUndo`, `btnRedo`):**
   - Direkter Zugriff in der Kopfzeile (`undo-2` / `redo-2`, Tooltips inkl. `Strg+Z` / `Strg+Y`), automatisch aktiviert/deaktiviert über `UndoRedoService`.
3. **5 Workspace-Tab-Buttons (`ToggleGroup`, `nav-tab-button`):**
   - `Stage & Fixtures` (`stage`, `#38BDF8`)
   - `LightDesk` (`sliders`, `#F59E0B`)
   - `Button Matrix` (`layout-grid`, `#A855F7`)
   - `Show-Timeline` (`audio-lines`, `#10B981`)
   - `I/O Patch` (`arrow-right-left`, `#2DD4BF`)
4. **Statusbereich (`statusArea` / `statusPill`):**
   - Ein- und ausblendende Status-Pille (120 ms Fade-In, Pause, 300 ms Fade-Out) für Rückmeldungen zu Speichern, Laden, Erstellen, Fehlern, Undo/Redo und Vollbild-Hinweis (`Drücke ESC zum Verlassen`).
5. **Rechte Steuerungs- & Statusleiste (`rightBox`):**
   - **`BLACKOUT` (`ToggleButton`):** Rotes `power`-Icon (aktiv: roter Hintergrund `.active` und weißes Icon). Ruft `DmxService.blackout()` auf und setzt alle DMX-Kanäle der 4 Universen auf `0`.
   - **`120` (Tap-Tempo-Button, `btn-tap-tempo`):** Viereckiger Button im Stil der `traffic-pill` (`#202020`, grüner Text `#10B981`, `30 px` Höhe). Beim Klicken wird über `TempoService` das geglättete Tempo (`30–300` BPM) berechnet; die Umrandung blinkt live im aktuellen BPM-Takt kurz grün auf (`#10B981`).
   - **Traffic-Pill (`40 DMX/s`):** Grünes `activity`-Icon mit Live-Aktualisierung der DMX-Paketrate über `DmxService.setOnRateUpdated`.
   - **`[■]` STOP-Button (`btn-stop-symbol`):** Roter, quadratischer Symbol-Button mit weißem `square`-Icon. Ruft `DmxService.blackout()` und `MatrixService.stopAll()` auf.

---

## 3. In-App Modal Overlay Architektur („Fenster im Fenster“)

Alle Dialoge öffnen sich in `MainWindow` über `showOverlay(Node)` auf einer halbtransparenten `overlayPane` (kein separates OS-Fenster) und schließen per `[✕]`, `Escape` oder Klick auf den abgedunkelten Hintergrund:

1. **`SettingsDialog` (`de.exit.jdmx.ui.dialog.SettingsDialog`):**
   - **Tab `Allgemein`:**
     - `Sprache` (`ComboBox` mit `FlagIcon`): Deutsch (`de`), English (`en`), Русский (`ru`), Badisch (`bd`), Schwäbisch (`swg`).
     - `UI-Skalierung`: `75%`, `80%`, `90%`, `100%`, `110%`, `120%`, `125%`, `150%`.
     - `Vollbild beim Programmstart` (`CheckBox`).
     - `Bestätigung vor dem Schließen bei ungespeicherten Szenen` (`CheckBox`).
     - `Automatisches Speichern`: `Deaktiviert`, `Alle 5 Minuten`, `Alle 10 Minuten`, `Alle 15 Minuten`.
     - `Standard-Projektverzeichnis`: `TextField` + `Durchsuchen...` (`DirectoryChooser`).
     - `Diagnose & Log-Datei`: Pfad (`~/jdmx/logs/jdmx.log`) + `Log-Ordner öffnen` + `Pfad kopieren` (Feedback `"Kopiert!"`).
   - **Tab `Shortcuts`:**
     - Tabelle für alle 12 `ShortcutAction`-Einträge (`NEW_PROJECT`, `OPEN_PROJECT`, `SAVE_PROJECT`, `SAVE_AS_PROJECT`, `UNDO`, `REDO`, `FULLSCREEN`, `TAB_STAGE`, `TAB_DESK`, `TAB_MATRIX`, `TAB_TIMELINE`, `TAB_IO`) mit interaktivem Aufnahme-Modus (`"Taste drücken..."`) und Reset-Button (`rotate-ccw`).
2. **`AboutUpdateDialog` (`de.exit.jdmx.ui.dialog.AboutUpdateDialog`):**
   - Umschalter zwischen Update-Kanal **`Release`** und **`Snapshot`** (`UpdateChannel`).
   - Anzeige von installierter Version + Build-Zeitstempel und neuester Version + Build-/Release-Zeitstempel.
   - Primäre Abfrage von `https://maven.root1.de` (`MavenMetadataParser`) mit GitHub-REST-API-Fallback (`exitishere42/JDMX`).
   - Nativer `MarkdownView` für Release Notes / Maven-Changelogs (`-changelog.md`).
   - Fortschrittsbalken und Plattform-Updater (Linux AppImage-Selbstersetzung, Linux/macOS JAR-Update, Windows `update-runner.bat`).
3. **`SupportDialog` (`de.exit.jdmx.ui.dialog.SupportDialog`):**
   - Underline-Tabs **`Feedback`** (`sparkles`) und **`Bugs`** (`alert-triangle`).
   - Eingabefelder für Name (optional), Kontakt/E-Mail (optional), Nachricht sowie Checkbox `"System- und Diagnosedaten mitsenden"` (nur im Bug-Tab, standardmäßig aktiv).
   - Asynchroner Versand über `SupportService` an Discord-Webhook/Bot (inkl. `jdmx-diagnostic.log` als Anhang bei Bugs) und Sitzungsverlauf (`Übermittelte Berichte`).
4. **`FixturePatchDialog` (`de.exit.jdmx.ui.dialog.FixturePatchDialog`):**
   - Suchfeld (`"Hersteller oder Modell suchen..."`) + Button `Datei importieren...` (`*.qxf`, `*.gdtf`).
   - Auswahl von Hersteller, Modell (`FixtureDefinition`) und DMX-Modus (`DmxMode`).
   - Konfiguration von Universum (`1–16`), Startadresse (`1–512`) und Anzahl (`1–32`).
   - Patched die Geräte in den Explorer (`Geräte`) und platziert sie nebeneinander auf `StageCanvasView`.
5. **`RenameItemDialog` (`de.exit.jdmx.ui.dialog.RenameItemDialog`):**
   - Umbenennen von Explorer-Elementen (`Enter` speichert, `Esc` bricht ab) mit Synchronisation zu Bühne, `SceneService` und `ChaserService`.
6. **`UniverseConfigDialog` (`de.exit.jdmx.ui.dialog.UniverseConfigDialog`):**
   - Öffnet sich per Zahnrad-Icon in `UniversePatchTable`: Art-Net Ziel-IP, UDP-Port, Subnet (`0–15`), Universe (`0–15`), Broadcast-Toggle sowie Hardware-Ausgaberate (Hz) und Anzeige des gewählten In-/Outputs.

---

## 4. Die 5 Workspace-Tabs im Detail

### Tab 1: `StageWorkspaceView` (`Stage & Fixtures`)
Horizontales `SplitPane` (Standard 78% links / 22% rechts):

1. **2D-Bühne (`StageCanvasView`, oben links):**
   - Stufenloser Mausrad-Zoom (`0.5x–3.5x`) auf Mausposition, Kamera-Pan per mittlerer Maustaste, Auswahl-Rechteck (Marquee), Multi-Selektion (`Shift`/`Strg`), Löschen selektierter Fixtures per `Entf` / `Backspace`.
   - Drag & Drop von Geräten aus dem `ProjectExplorerView` auf die Bühne.
   - **`StageFixtureNode`:** 36×36 px Gehäuse mit 34 px Linse; zeigt gedimmte RGB-Farbe bzw. 3200K Warmweiß (`#FFE4B5`) für reine Dimmer, Strobe-Puls sowie einen Pan/Tilt-Tracker-Punkt mit WCAG-Kontrastumschaltung. Bei Hover/Selektion erscheint ein Namens-Badge (`Name [U.Adr]`); bei Selektion erscheinen rote (X) und grüne (Y) Transformations-Gizmo-Pfeile (inkl. Multi-Drag).
   - **Live-Icon-Synchronisation:** Alle Bühnen-Icons und das aktive Control Dock spiegeln DMX-Änderungen aus LightDesk, Szenen, Chasern, Matrix, Timeline, Blackout und MIDI/Inputs in Echtzeit (`FixtureVisualState`).
2. **24/7 Steuerungs-Dock (`DeviceControlDock`, unten links, 220 px Höhe):**
   - **`IntensityModuleView` (fest 300 px breit):** 5 Quick-Buttons (`VL`, `70`, `50`, `30`, `0`), vertikale Slider für `Dimmer` (`0–100`) und `Strobo` (`0–25`), 2×2-Tastenblock (`Auf`, `Zu`, `Lumos`, `Nox`).
   - **`ColorModuleView` (50% der verbleibenden Breite):** Interaktiver HSV-Farbkreis (`Canvas`) mit je 4 Farb-Preset-Buttons links und rechts (Linksklick: anwenden, Rechtsklick: aktuelle Farbe speichern).
   - **`PositionModuleView` (50% der verbleibenden Breite):** `Mitte`-Button (`btnHome`, setzt Pan/Tilt auf 50%), 2D-XY-Pad (`Canvas`), vertikaler `Tilt`-Slider (`0–100`) und horizontaler `Pan`-Slider (`0–100`).
3. **Rechte Seitenleiste (`ProjectExplorerView`, Standard 300 px, ein-/ausklappbar):**
   - Header mit Titel, `+`-Button (`ExplorerAddMenu`: `Gerät`, `Gerätegruppe`, `Chaser`, `Effekt`, `Preset`), `Bookmark`-Button (`btnSceneDump` zum Erstellen eines Szenen-Snapshots aller Bühnen-Fixtures) und Einklapp-Button (`arrow-right-to-line`). Bei eingeklapptem Explorer erscheint oben rechts auf der Bühne der Ausklapp-Button (`arrow-left-to-line`).
   - `TreeView<ExplorerItem>` mit 5 Standard-Ordnern (`Geräte`, `Gerätegruppen`, `Presets`, `Szenenlisten`, `Effekte`), Drag & Drop zur Sortierung und Gruppenzuweisung, bidirektionaler Bühnen-Selektion, Doppelklick zum Aktivieren von Szenen bzw. Öffnen von Chasern/Effekten, sowie Rechtsklick-Kontextmenü (`Umbenennen`, `Entfernen`).
   - **Eingebetteter `ChaserDockEditorView`:** Ersetzt bei Doppelklick auf einen Chaser/Effekt den Baum im Dock. Bietet `Play`/`Pause`/`Stop`, `BPM:`-Spinner (`20–400`), `Tap`-Button, Richtungs-Dropdown (`Vorwärts`, `Rückwärts`, `Ping-Pong`, `Zufall`), `+ Szene hinzufügen` und Step-Karten (Szenenwahl, Hoch/Runter/Löschen, `Halten:` 20–10000 ms, `Fade:` 0–5000 ms).

---

### Tab 2: `LightDeskWorkspaceView` (`LightDesk`)
- **Header:** Dropdown `Universum: [ Universum 1..4 ]`.
- **Oben (78%): `CanvasDeskView` + `DeskScrollBar`:**
  - Performance-optimierte 1-Canvas-Faderbank für alle 512 DMX-Kanäle (32 Kanäle gleichzeitig sichtbar, horizontales Scrollen per Mausrad oder Custom-Scrollbar `DeskScrollBar`).
  - Pro Kanal: Funktions-Icon oben (`DeskChannelIconRenderer` für Dimmer, RGBW/A/UV, Color Wheel, Pan/Tilt inkl. `F`-Markierung bei 16-Bit, Gobo, Prisma, Shutter, Speed, Effect, Maintenance, Generic), Hover-Tooltip (`IconTooltip`), vertikaler Fader (Click & Drag; Doppelklick oder Rechtsklick setzt Kanal auf `0`), DMX-Wert (`0–255`) und Kanalnummer (`1–512`).
- **Unten (22%): `DeskFixtureBarView` (`Fixture-Liste`):**
  - Zeigt alle gepatchten Fixtures des aktiven Universums (`Brand Model │ Start–End │ N Kanäle`). Ein Klick auf ein Gerät scrollt `CanvasDeskView` direkt zu dessen Startkanal.

---

### Tab 3: `MatrixWorkspaceView` (`Button Matrix`)
Horizontales `SplitPane` (Standard 78% links / 22% rechts, Breite & Einklapp-Zustand mit Tab 1 synchronisiert):
- **Links (`mainArea`):**
  - Dynamisches `GridPane` aus quadratischen `96×96 px` Slots, passt sich automatisch an die verfügbare Breite und Höhe an (Mindestdimensionen konfigurierbar über `MatrixGridDefinition`, Standard 4×8).
  - **Leere Slots (`.matrix-slot-outline`):** Akzeptieren Drag & Drop aus dem Explorer (`PRESET`, `CUELIST`, `EFFECT`) und erzeugen Flash-Buttons. Rechtsklick (`MatrixButtonContextMenu`) bietet `Fader erstellen` (2 Slots hoch nach oben; in der obersten Zeile deaktiviert).
  - **Belegte Buttons (`.matrix-pad-btn`):** Auslösen per Maus (Drücken/Loslassen) oder MIDI; aktives Feedback über `.matrix-pad-active`. Rechtsklick bietet `Zu Fader umwandeln`, `MIDI -> MIDI Learn` (Live-Aufnahme `"Record..."` mit Erfolgs-Haken) und `Löschen`.
  - **Fader-Karten (`.matrix-fader-card`):** Belegen 2 übereinanderliegende Slots (Label, vertikaler `Slider` 0–255, Live-Wert). Rechtsklick bietet `Löschen`.
- **Rechts:** Vollwertige `ProjectExplorerView`-Instanz.

---

### Tab 4: `ShowTimelineWorkspaceView` (`Show-Timeline`)
Horizontales `SplitPane` (Standard 78% links / 22% rechts, synchronisiert mit Stage & Matrix):
- **Links (`TimelineMainView`):**
  - **Toolbar:** `Play`/`Pause` (auch `Leertaste`), `Stop` (Doppelklick scrollt an den Anfang), Zeitanzeige (`mm:ss.SSS` bzw. `mm:ss.SSS / mm:ss.SSS`), Grid-Snap-Auswahl (`Frei`, `1/4 Sekunde`, `1/2 Sekunde`, `1 Sekunde`, `5 Sekunden`, `10 Sekunden`, `30 Sekunden`, `1 Minute`), `btnFollowPlayhead` (`crosshair`-Toggle), Zoom-Buttons (`zoom-out`, `100%`, `zoom-in`).
  - **Linke Track-Header-Leiste (`160 px`):** `TimelineTrackHeaderBox` mit Track-/Songname (Doppelklick für Inline-Rename), `M` (Mute) und `S` (Solo) Buttons, Drag & Drop von Audiodateien, Rechtsklick-Kontextmenü (`Song zuweisen...`, `Spur umbenennen`, `Song entfernen`, `Track hinzufügen`, `Track löschen`) und `+`-Button für neue Spuren.
  - **Rechtes `TimelineGridView` (GPU-Layer-Viewport):**
    - Festes `1 s`-Major / `250 ms`-Minor Hintergrund-Zeitraster.
    - **Audio-Clips:** Gekachelte 3-Band-Rekordbox-Wellenform (`LOW` `#2253D9`, `MID` `#D97706`, `HIGH` `#FFFFFF`) mit präziser Audio-Hardware-Clock-Synchronisation (20 ms Takt + Soft-PLL).
    - **Szenen-Clips:** Farbiges Daslight-Design mit Dauerformat `00m08s80`, reinweißem Rahmen und grünem Play-Symbol bei aktiver Befeuerung durch den Playhead (`applyScene` beim Eintritt, `deactivateScene` beim Verlassen/Stop).
    - **Interaktionen:** `Strg + Mausrad` Zoom auf Mausposition, Playhead-Scrubbing am oberen Dreieck, stufenloses Clip-Verschieben (`MOVE`) und bilaterales Kanten-Resizing (`RESIZE_LEFT`/`RESIZE_RIGHT` mit Grid-Snapping, während aktiver Wiedergabe gesperrt).
    - **Kontextmenü (`TimelineContextMenu`):** `Test`, `Farbe` (kaskadierendes `TimelineColorFlyout` mit 6 Studiofarben `#FACC15`, `#38BDF8`, `#10B981`, `#EF4444`, `#8B5CF6`, `#EC4899` und automatischem WCAG-Textkontrast) sowie `Löschen` auf Clips.
- **Rechts (`ShowTimelineExplorerView`, Standard 300 px):**
  - Tabs `[Inspektor]` (`TimelineInspectorView`, aktuell Platzhalter `"Kein Element ausgewählt"`) und `[Explorer]` (Ordner `Songs` und `Szenen`) sowie `+`-Button (`ShowTimelineAddMenu` → `Song` für MP3/WAV-Import).
  - Unterstützt externes Datei-Drag & Drop, Drag & Drop ins Grid, Doppelklick sowie Rechtsklick-Menüs für Songs (`In Timeline auf Spur 1 legen`, `Auf neuer Spur einfügen`, `Aus Explorer entfernen`) und Szenen (`Szene aktivieren`, `In Timeline einfügen`).

---

### Tab 5: `IOWorkspaceView` (`I/O Patch`)
- **Oben: `UniversePatchTable` (`I/O Routing`):**
  - Button `Hardware suchen` zum Aktualisieren von Netzwerk-, USB-DMX- und MIDI-Geräten.
  - 4 Zeilen (`Universum 1` bis `Universum 4`) mit Spalten für `Input`, `Output` (Default Universum 1: `Art-Net (127.0.0.1, Uni 0)`), `Merge` (`HTP`, `LTP`, `Override`), `Status` (`Aktiv`/`Inaktiv`) und Zahnrad-Button (`UniverseConfigDialog`).
- **Unten: `InterfaceManagerView` (3 Hardware-Karten):**
  - **`NetworkRoutingCard` (`Netzwerk & Art-Net`):** Schnittstellen-Dropdown, IP-Adresse, Subnetz, Broadcast, Port `6454 UDP`, `40 DMX/s`.
  - **`UsbDmxRoutingCard` (`USB-DMX Interfaces`):** Port-Dropdown (`jSerialComm` / `jusb2dmx`), `250.000 Baud`, Status, Button `Test-Signal senden`.
  - **`MidiRoutingCard` (`MIDI-Controller`):** Geräte-Dropdown (`javax.sound.midi`), Status, `Letztes Signal` mit grüner Signal-LED (250 ms Blinken bei eingehenden MIDI-Daten).

---

## 5. Querschnittsfunktionen & DMX Core Regeln

1. **Fixture-Bibliothek & Parser (`FixtureLibraryService`, `QxfParser`, `GdtfParser`):**
   - 10 eingebaute `.qxf`-Profile (`Generic Dimmer`, `Generic RGB Par`, `Generic RGBW Par`, `Generic Moving Head Spot`, `Cameo FLAT PRO 7`, `EUROLIGHT DMX-Gigastrobe`, `INVOLIGHT COBPAR65T`, `COBPAR70WH`, `COBPAR90T/BK`, `COBPAR100W`).
   - Automatischer Scan von `~/QLC+/Fixtures` (und weiteren QLC+-Standardpfaden) + manueller `.qxf`/`.gdtf`-Import.
   - Unterstützung von 19 `ChannelType`-Typen inkl. 16-Bit `PAN_FINE` / `TILT_FINE`.
2. **16-Bit Pan/Tilt & DMX-Schutz:**
   - Bei vorhandenen Fine-Kanälen skaliert `DmxService.setPosition` auf `0..65535` (Coarse + Fine Byte).
   - Bei `Fade` (`SceneService`) wird über `25 ms`-Intervalle linear interpoliert (`<= 25 ms` = sofortiger Snap).
3. **UI-Skalierung & Mehrsprachigkeit:**
   - Virtuelle Viewport-Skalierung (`MainWindow` mit JavaFX `Scale`, Bereich `0.5–2.5`) inkl. proportional skalierter Popups.
   - 5 Sprachen (`de`, `en`, `ru`, `bd`, `swg`) mit Live-Umschaltung via `I18n`.
4. **Verbindlicher UI-Designstandard (Neutral Studio Dark):**
   - **Farben (100 % neutrales Grau, kein Blaugrau/Slate/Zinc):** Base `#121212`, Surface 1 (Panels/Bars) `#181818`, Surface 2 (Karten/Zeilen/Inputs) `#1E1E1E`, Surface 3 (Buttons/Hover) `#262626` / `#2E2E2E`, Rahmen `#2C2C2C` (Container) & `#383838` (Buttons/Inputs).
   - **Eckenrundung:** Einheitlich **`4px`** auf allen Buttons, Inputs, Dropdowns, Listen-Zeilen, Matrix-Pads, Popups und Dialogen (`0px` nur auf angedockten Full-Bleed-Leisten, Kreis nur auf Status-LEDs).
   - **Signalfarben:** `#38BDF8` (Fokus/Selektion), `#10B981` (Live/Aktiv), `#DC2626` (Stop/Blackout), `#F59E0B` (Fader/DMX-Adresse).

---

## 6. Implementierungsstatus & Offene Ausbauziele

### Bereit & getestet (566 JUnit-5-Tests grün)
- [x] **Core & Build:** Java 21 LTS, OpenJFX 21, Maven-Packaging (`jdmx-<version>-all.jar`), `maven.root1.de` Release/Snapshot-Deployment.
- [x] **DMX Core & Art-Net:** 4×512 Universen, 40 Hz Loop, `ArtNetSender`/`ArtNetPacketBuilder`, 16-Bit Pan/Tilt, Live-Visual-State-Sync.
- [x] **Fixture-System:** `.qxf` & `.gdtf` Parser, 10 eingebaute Profile, QLC+-Ordner-Scan, Kollisionsprüfung, `FixturePatchDialog`.
- [x] **Persistenz & Undo/Redo:** `.jdmx` JSON-Projektspeicherung, `settings.json` + projektgebundene Settings, 50-Step `UndoRedoService`.
- [x] **Alle 5 UI-Workspaces:** Stage & Fixtures (inkl. 220 px Control Dock & Chaser-Editor), LightDesk (512-Ch Canvas-Bank), Button Matrix (inkl. 2-Slot-Fader & MIDI Learn), Show-Timeline (3-Band Rekordbox-Waveform, Multitrack-Audio, Szenen-Clips, Kontextmenü/Flyout), I/O Patch.
- [x] **Querschnitt:** 6 In-App-Dialoge, 12 konfigurierbare Shortcuts, 5 Sprachen (`de`/`en`/`ru`/`bd`/`swg`), UI-Skalierung, Updater (`Release`/`Snapshot` + Markdown-Changelog), Support-Dialog (Discord + Log-Upload), `TempoService` + Tap-Tempo-Button (`HeaderBar` mit Live-Beat-Blinken, Chaser-Sync & Projekt-Persistenz).

### Geplante / Offene Ausbauziele
- [ ] **Echter HTP/LTP-Mixer & Grand Master:** Laufzeit-Merging mehrerer Quellen (Szenen, Fader, Matrix, Chaser) anhand `MergeMode` sowie globaler Grand Master und Motorfader-Feedback (Behringer BCF2000 / X-Touch Compact).
- [ ] **Echter USB-DMX-Output & Art-Net-In:** Serielle DMX-Frame-Ausgabe über `jSerialComm`/`jusb2dmx` sowie Art-Net-Empfang.
- [ ] **Timeline-Erweiterungen:** Element-Editoren im `TimelineInspectorView` und automatische Audio-Beat-Erkennung.

---

## 7. Änderungshistorie (Living Requirements)

| Datum | Version | Änderung / Spezifikation |
| :--- | :--- | :--- |
| **2026-12-18** | `0.40.0-SNAPSHOT` | **Tap-Tempo UI-Button (Phase 1) & Spec-Vollabgleich:** Grüner viereckiger Tap-Tempo/BPM-Button (`30–300` BPM) in `HeaderBar` ergänzt; 5 Sprachen (`de`, `en`, `ru`, `bd`, `swg`) inkl. Badisch & Schwäbisch verankert; `jdmx-spec.md` vollständig mit der realen Codebase abgeglichen und veraltete/nicht existente Einträge bereinigt. 566 Tests grün. |
| **2026-12-02** | `0.39.0` | **Live Fixture Icon Sync, QXF-Profile & Matrix/Timeline-Ausbau:** Echtzeit-DMX-Synchronisation der Bühnen-Icons (`FixtureVisualState`), 6 zusätzliche eingebaute Show-QXF-Profile + `~/QLC+/Fixtures`-Scan, Matrix Drag & Drop + Flash + MIDI Learn sowie Timeline-Clip-Löschen und volle `.jdmx`-Timeline-Persistenz. |
| **2026-11-29** | `0.38.0` | **Timestamp-Updater & Markdown-Changelog:** Build-Zeitstempel-Vergleich für Snapshots, `changelog.md` Maven-Artefakt und nativer In-App `MarkdownView` im `AboutUpdateDialog`. |
| **2026-11-29** | `0.37.0` | **Maven-Repository (`maven.root1.de`) & One-Liner Installer:** `MavenMetadataParser` mit GitHub-Fallback, `install.ps1` (Windows) & `install.sh` (Linux), Release/Snapshot-Umschalter. |
| **2026-11-28** | `0.35.0–0.36.0` | **Tab 5 Neuausrichtung & Update-Kanal:** `IOWorkspaceView` als reine I/O- & Hardware-Zentrale (`NetworkRoutingCard`, `UsbDmxRoutingCard`, `MidiRoutingCard`) + duales Update-Kanal-System (`RELEASE` / `SNAPSHOT`). |
| **2026-11-26–27** | `0.30.0–0.34.0` | **Timeline Szenen-Clips, Daslight-Design & Farb-Flyout:** Drag & Drop von Szenen auf Spuren, Playhead-Aktivierung/-Deaktivierung, bilaterales Resizing mit Grid-Snapping, weißer Aktiv-Rahmen (`[▶]`), `TimelineContextMenu` + 6-Farben-`TimelineColorFlyout`. |
| **2026-11-25** | `0.27.0–0.29.0` | **Matrix-Neuaufbau, Track Mute/Solo & Explorer-Sync:** `MatrixWorkspaceView` mit dynamischem Slot-Grid, Fader-Karten & MIDI Learn; DAW Mute (`M`) / Solo (`S`) in `TimelineTrackHeaderBox`; synchronisierte Explorer-Breiten über Stage, Matrix & Timeline. |
| **2026-11-23–24** | `0.25.0–0.26.4` | **Rekordbox 3-Band-Waveform & GPU-Timeline:** `ThreeBandFilter` (`LOW/MID/HIGH`), Soundkarten-Master-Clock + Soft-PLL, GPU-Layer-Viewport mit Kachel-Cache und Page-Turn-Follow. |
| **2026-11-20–22** | `1.21.0–1.21.10` | **UI-Skalierung, Settings-Persistenz & Support-System:** Virtuelle Viewport-Skalierung (`75%–150%`), `settings.json` Persistenz, `SupportDialog` mit Discord-Webhook/Bot & `jdmx-diagnostic.log`-Anhang. |
| **2026-11-04–15** | `1.0–1.20.x` | **Grundaufbau:** `HeaderBar`, `StageWorkspaceView` mit 220 px `DeviceControlDock` & `ChaserDockEditorView`, `LightDeskWorkspaceView` (`CanvasDeskView`), `ShowTimelineWorkspaceView` mit JLayer-Multitrack-Audio. |
