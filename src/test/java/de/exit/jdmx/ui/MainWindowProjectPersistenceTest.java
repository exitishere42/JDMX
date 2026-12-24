package de.exit.jdmx.ui;

import de.exit.jdmx.core.model.ExplorerItem;
import de.exit.jdmx.core.model.ExplorerItemType;
import de.exit.jdmx.core.model.FixtureDefinition;
import de.exit.jdmx.core.model.FixtureInstance;
import de.exit.jdmx.core.model.SceneDefinition;
import de.exit.jdmx.core.model.ChaserDefinition;
import de.exit.jdmx.core.project.model.ChaserDataDto;
import de.exit.jdmx.core.project.model.FixtureDataDto;
import de.exit.jdmx.core.project.model.ProjectData;
import de.exit.jdmx.core.project.model.SceneDataDto;
import de.exit.jdmx.core.project.model.SettingsDataDto;
import de.exit.jdmx.core.project.model.UniverseDataDto;
import de.exit.jdmx.service.DmxService;
import de.exit.jdmx.service.ProjectStorageService;
import de.exit.jdmx.service.ShortcutService;
import javafx.application.Platform;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests für die Snapshot- und Wiederherstellungslogik von Projekten in {@link MainWindow}.
 */
class MainWindowProjectPersistenceTest {

    @BeforeAll
    static void initJavaFx() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException e) {
            // Bereits initialisiert
            latch.countDown();
        }
        assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
    }

    @AfterEach
    void resetLocale() {
        de.exit.jdmx.core.i18n.I18n.setLanguage("de");
    }

    @Test
    @DisplayName("Soll buildCurrentProjectData und applyProjectData konsistent ausführen")
    void shouldBuildAndApplyProjectDataConsistently() throws InterruptedException {
        CountDownLatch testLatch = new CountDownLatch(1);

        Platform.runLater(() -> {
            try {
                MainWindow window = new MainWindow(new ShortcutService(), new DmxService());

                // Test-Projektdaten anwenden (Universum 1)
                UniverseDataDto u0 = UniverseDataDto.of(0, "Kein Input", "Art-Net Output", "192.168.1.42", 2, 0, 0);
                FixtureDataDto f0 = new FixtureDataDto(
                        "fix-test-1", "Generic Dimmer Test", "generic-dimmer", "Generic", "Generic Dimmer", "1-Channel",
                        1, 5, 200.0, 150.0
                );

                ProjectData testProject = new ProjectData(
                        ProjectData.CURRENT_VERSION,
                        "SnapshotTest",
                        "2026-11-06T20:00:00Z",
                        List.of(u0),
                        List.of(f0)
                );

                window.applyProjectData(testProject);

                // Prüfen ob DmxService die Konfiguration übernommen hat
                assertThat(window.getDmxService().getUniverseConfig(0).artNetIp()).isEqualTo("192.168.1.42");
                assertThat(window.getDmxService().getUniverseConfig(0).artNetUniverse()).isEqualTo(2);

                // Snapshot erstellen
                ProjectData snapshot = window.buildCurrentProjectData();
                assertThat(snapshot).isNotNull();
                assertThat(snapshot.universes()).isNotEmpty();
                assertThat(snapshot.universes().get(0).artNetIp()).isEqualTo("192.168.1.42");
                assertThat(snapshot.fixtures()).hasSize(1);
                assertThat(snapshot.fixtures().get(0).name()).isEqualTo("Generic Dimmer Test");
                assertThat(snapshot.fixtures().get(0).stageX()).isEqualTo(200.0);
                assertThat(snapshot.fixtures().get(0).stageY()).isEqualTo(150.0);
            } finally {
                testLatch.countDown();
            }
        });

        assertThat(testLatch.await(5, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    @DisplayName("Soll MainWindow ohne default.jdmx initialisieren und mit currentProjectFile == null starten")
    void shouldStartWithNullProjectFileAndNoDefaultFile() throws InterruptedException {
        CountDownLatch testLatch = new CountDownLatch(1);

        Platform.runLater(() -> {
            try {
                MainWindow window = new MainWindow(new ShortcutService(), new DmxService());
                assertThat(window.getCurrentProjectFile()).isNull();

                // AutoSave bei unbenanntem Projekt darf keine Datei anlegen
                window.autoSave();
                assertThat(window.getCurrentProjectFile()).isNull();
            } finally {
                testLatch.countDown();
            }
        });

        assertThat(testLatch.await(5, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    @DisplayName("Soll bei newProject alle Services vollständig leeren und currentProjectFile auf null setzen")
    void shouldCleanAllServicesOnNewProject() throws InterruptedException {
        CountDownLatch testLatch = new CountDownLatch(1);

        Platform.runLater(() -> {
            try {
                MainWindow window = new MainWindow(new ShortcutService(), new DmxService());

                // Szenen und Chaser hinzufügen
                window.getStageWorkspaceView().getSceneService().captureScene("sc-1", "Test-Szene", 200, List.of());
                window.getStageWorkspaceView().getChaserService().createChaser("ch-1", "Test-Chaser", 120.0);
                assertThat(window.getStageWorkspaceView().getSceneService().getAllScenes()).isNotEmpty();
                assertThat(window.getStageWorkspaceView().getChaserService().getAllChasers()).isNotEmpty();

                // newProject aufrufen
                window.newProject();

                assertThat(window.getCurrentProjectFile()).isNull();
                assertThat(window.getStageWorkspaceView().getSceneService().getAllScenes()).isEmpty();
                assertThat(window.getStageWorkspaceView().getChaserService().getAllChasers()).isEmpty();
                assertThat(window.getStageWorkspaceView().getStageCanvasView().getPlacedFixtures()).isEmpty();
            } finally {
                testLatch.countDown();
            }
        });

        assertThat(testLatch.await(5, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    @DisplayName("Soll beim Laden eines Projekts vorherige Szenen und Chaser restlos entfernen")
    void shouldCleanPreviousStateWhenOpeningNewProject(@TempDir Path tempDir) throws Exception {
        CountDownLatch testLatch = new CountDownLatch(1);
        File projectFile = tempDir.resolve("sample.jdmx").toFile();

        SceneDataDto sNew = new SceneDataDto("sc-new", "Frische Szene", 100, Map.of(0, Map.of(1, 255)));
        ProjectData projectData = new ProjectData(
                ProjectData.CURRENT_VERSION,
                "SampleProject",
                "2026-11-10T12:00:00Z",
                List.of(),
                List.of(),
                List.of(),
                List.of(sNew),
                List.of()
        );
        new ProjectStorageService().saveProject(projectData, projectFile);

        Platform.runLater(() -> {
            try {
                MainWindow window = new MainWindow(new ShortcutService(), new DmxService());

                // Altzustand mit alten Szenen belegen
                window.getStageWorkspaceView().getSceneService().captureScene("sc-old", "Alte Szene", 500, List.of());
                assertThat(window.getStageWorkspaceView().getSceneService().getScene("sc-old")).isNotNull();

                // Projekt laden
                window.loadProject(projectFile);

                assertThat(window.getCurrentProjectFile()).isEqualTo(projectFile);
                assertThat(window.getStageWorkspaceView().getSceneService().getScene("sc-old")).isNull();
                assertThat(window.getStageWorkspaceView().getSceneService().getScene("sc-new")).isNotNull();
            } finally {
                testLatch.countDown();
            }
        });

        assertThat(testLatch.await(5, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    @DisplayName("Soll Profileinstellungen (Sprache, Fullscreen, Shortcuts) im Projekt speichern und laden")
    void shouldPersistAndRestoreSettingsInMainWindow(@TempDir Path tempDir) throws Exception {
        CountDownLatch testLatch = new CountDownLatch(1);
        File projectFile = tempDir.resolve("profile_test.jdmx").toFile();

        Platform.runLater(() -> {
            try {
                MainWindow window = new MainWindow(new ShortcutService(), new DmxService());

                // Einstellungen anpassen
                window.getSettingsService().setLanguage("en");
                window.getSettingsService().setFullscreen(true);
                window.getSettingsService().setConfirmExit(false);
                window.getSettingsService().setAutoSaveInterval("Alle 5 Minuten");
                window.getSettingsService().setDefaultFolder("D:\\Shows");
                window.getShortcutService().setShortcut(
                        de.exit.jdmx.service.ShortcutAction.SAVE_PROJECT,
                        new javafx.scene.input.KeyCodeCombination(javafx.scene.input.KeyCode.F9)
                );

                // Projekt speichern
                window.saveCurrentProject(projectFile);
                assertThat(projectFile).exists().isNotEmpty();

                // Auf neues leeres Projekt zurücksetzen - Benutzereinstellungen bleiben erhalten!
                window.newProject();
                assertThat(window.getSettingsService().isFullscreen()).isTrue();
                assertThat(window.getSettingsService().getLanguage()).isEqualTo("en");

                // Einstellungen vorübergehend auf Werks-Defaults für Reload-Test zurücksetzen
                window.getSettingsService().resetDefaults(window.getShortcutService());
                assertThat(window.getSettingsService().isFullscreen()).isFalse();

                // Projekt wieder laden
                window.loadProject(projectFile);

                assertThat(window.getSettingsService().getLanguage()).isEqualTo("en");
                assertThat(window.getSettingsService().isFullscreen()).isTrue();
                assertThat(window.getSettingsService().isConfirmExit()).isFalse();
                assertThat(window.getSettingsService().getAutoSaveInterval()).isEqualTo("Alle 5 Minuten");
                assertThat(window.getSettingsService().getDefaultFolder()).isEqualTo("D:\\Shows");
                assertThat(window.getShortcutService().getDisplayText(de.exit.jdmx.service.ShortcutAction.SAVE_PROJECT)).contains("F9");
            } finally {
                testLatch.countDown();
            }
        });

        assertThat(testLatch.await(5, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    @DisplayName("Soll Button Matrix Belegungen im Projekt speichern und wiederherstellen")
    void shouldPersistAndRestoreMatrixButtons(@TempDir Path tempDir) throws Exception {
        CountDownLatch testLatch = new CountDownLatch(1);
        File projectFile = tempDir.resolve("matrix_test.jdmx").toFile();

        Platform.runLater(() -> {
            try {
                MainWindow window = new MainWindow(new ShortcutService(), new DmxService());

                // Matrix-Buttons belegen
                window.getMatrixService().assignTarget(0, de.exit.jdmx.core.model.MatrixTargetType.SCENE, "scene-1", "Bühne Blau");
                window.getMatrixService().setTriggerMode(0, de.exit.jdmx.core.model.MatrixTriggerMode.TOGGLE);
                window.getMatrixService().setButtonColor(0, "#03DAC6");

                window.getMatrixService().assignTarget(1, de.exit.jdmx.core.model.MatrixTargetType.CHASER, "chaser-1", "Strobe");
                window.getMatrixService().setTriggerMode(1, de.exit.jdmx.core.model.MatrixTriggerMode.FLASH);
                window.getMatrixService().setButtonColor(1, "#EF4444");

                // Projekt speichern
                ProjectData data = window.buildCurrentProjectData();
                new ProjectStorageService().saveProject(data, projectFile);

                // Zurücksetzen
                window.resetProjectState();
                assertThat(window.getMatrixService().getGrid().getButton(0).isAssigned()).isFalse();

                // Projekt laden
                ProjectData loaded = new ProjectStorageService().loadProject(projectFile);
                window.applyProjectData(loaded);

                // Verifizieren
                assertThat(window.getMatrixService().getGrid().getButton(0).isAssigned()).isTrue();
                assertThat(window.getMatrixService().getGrid().getButton(0).name()).isEqualTo("Bühne Blau");
                assertThat(window.getMatrixService().getGrid().getButton(0).triggerMode()).isEqualTo(de.exit.jdmx.core.model.MatrixTriggerMode.TOGGLE);
                assertThat(window.getMatrixService().getGrid().getButton(0).color()).isEqualTo("#03DAC6");

                assertThat(window.getMatrixService().getGrid().getButton(1).isAssigned()).isTrue();
                assertThat(window.getMatrixService().getGrid().getButton(1).name()).isEqualTo("Strobe");
                assertThat(window.getMatrixService().getGrid().getButton(1).triggerMode()).isEqualTo(de.exit.jdmx.core.model.MatrixTriggerMode.FLASH);
                assertThat(window.getMatrixService().getGrid().getButton(1).color()).isEqualTo("#EF4444");

                testLatch.countDown();
            } catch (Exception e) {
                e.printStackTrace();
                testLatch.countDown();
            }
        });

        assertThat(testLatch.await(5, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    @DisplayName("Persistiert und stellt Fader (1x2) und Encoder (1x1) der Button Matrix samt Zielen wieder her")
    void shouldPersistAndRestoreMatrixFadersAndEncoders(@TempDir Path tempDir) throws Exception {
        CountDownLatch testLatch = new CountDownLatch(1);
        File projectFile = tempDir.resolve("matrix_controls_test.jdmx").toFile();
        java.util.concurrent.atomic.AtomicReference<Throwable> failure = new java.util.concurrent.atomic.AtomicReference<>();

        Platform.runLater(() -> {
            try {
                MainWindow window = new MainWindow(new ShortcutService(), new DmxService());
                var matrixView = window.getMatrixWorkspaceView();

                // Fader bei topRow=0, col=2 (untere Zelle row=1, col=2) mit Szene
                matrixView.convertSlotToFader(1, 2);
                int faderSlot = 1 * matrixView.getCols() + 2;
                window.getMatrixService().assignTarget(faderSlot, de.exit.jdmx.core.model.MatrixTargetType.SCENE, "scene-fader", "Dimmer Master");

                // Unbelegter Fader bei topRow=0, col=4 (untere Zelle row=1, col=4)
                matrixView.convertSlotToFader(1, 4);

                // Encoder bei row=2, col=3 mit Effekt/Chaser
                matrixView.convertSlotToEncoder(2, 3);
                int encoderSlot = 2 * matrixView.getCols() + 3;
                window.getMatrixService().assignTarget(encoderSlot, de.exit.jdmx.core.model.MatrixTargetType.CHASER, "chaser-enc", "Speed");

                // Sound2Light-Button bei row=3, col=1
                matrixView.createSound2LightAtSlot(3, 1);

                // Projekt speichern
                ProjectData data = window.buildCurrentProjectData();
                new ProjectStorageService().saveProject(data, projectFile);

                // Zurücksetzen
                window.resetProjectState();
                assertThat(matrixView.hasFaderAt(0, 2)).isFalse();
                assertThat(matrixView.hasEncoderAt(2, 3)).isFalse();

                // Projekt laden
                ProjectData loaded = new ProjectStorageService().loadProject(projectFile);
                window.applyProjectData(loaded);

                // Verifizieren
                assertThat(matrixView.hasFaderAt(0, 2)).isTrue();
                assertThat(matrixView.hasFaderAt(0, 4)).isTrue();
                assertThat(matrixView.hasEncoderAt(2, 3)).isTrue();
                assertThat(matrixView.hasSound2LightAt(3, 1)).isTrue();

                var restoredFaderBtn = window.getMatrixService().getGrid().getButton(faderSlot);
                assertThat(restoredFaderBtn).isNotNull();
                assertThat(restoredFaderBtn.isAssigned()).isTrue();
                assertThat(restoredFaderBtn.targetId()).isEqualTo("scene-fader");

                var restoredEncoderBtn = window.getMatrixService().getGrid().getButton(encoderSlot);
                assertThat(restoredEncoderBtn).isNotNull();
                assertThat(restoredEncoderBtn.isAssigned()).isTrue();
                assertThat(restoredEncoderBtn.targetId()).isEqualTo("chaser-enc");
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                testLatch.countDown();
            }
        });

        assertThat(testLatch.await(5, TimeUnit.SECONDS)).isTrue();
        if (failure.get() != null) {
            throw new AssertionError(failure.get());
        }
    }

    @Test
    @DisplayName("Persistiert und stellt Sound2Light-Engine-Einstellungen sowie Device-Group-Profile wieder her")
    void shouldPersistAndRestoreSound2LightSettingsAndGroupProfiles(@TempDir Path tempDir) throws Exception {
        CountDownLatch testLatch = new CountDownLatch(1);
        File projectFile = tempDir.resolve("s2l_settings_test.jdmx").toFile();
        java.util.concurrent.atomic.AtomicReference<Throwable> failure = new java.util.concurrent.atomic.AtomicReference<>();

        Platform.runLater(() -> {
            try {
                MainWindow window = new MainWindow(new ShortcutService(), new DmxService());
                var s2l = window.getMatrixWorkspaceView().getSound2LightService();
                s2l.setSelectedAudioSource("Line-In");
                s2l.getLocks().setColorLocked(true);
                s2l.getLocks().setMovementLocked(false);
                s2l.getLocks().setStrobeDisabled(true);
                s2l.setInputGain(2.4);
                s2l.setEnergyThresholds(new de.exit.sound2light.api.EnergyThresholds(0.24, 0.42, 2.10, 0.72, 1.55));

                var explorer = window.getStageWorkspaceView().getExplorerService();
                var group = new de.exit.jdmx.core.model.ExplorerItem(
                        "grp-s2l", "Schenkel Links", de.exit.jdmx.core.model.ExplorerItemType.GROUP,
                        false, "layers", javafx.scene.paint.Color.web("#34D399"));
                group.setSound2LightEnabled(false);
                group.setSound2LightProfile(new de.exit.sound2light.api.GroupProfile(
                        de.exit.sound2light.api.GroupProfile.ColorRole.ACCENT,
                        de.exit.sound2light.api.GroupProfile.DimmerMode.BEAT_PULSE,
                        true,
                        false,
                        180.0,
                        false
                ));
                explorer.addItemToFolder(de.exit.jdmx.service.ProjectExplorerService.FOLDER_GROUPS_ID, group);

                ProjectData data = window.buildCurrentProjectData();
                new ProjectStorageService().saveProject(data, projectFile);

                window.resetProjectState();
                s2l.setSelectedAudioSource("Standard");
                s2l.getLocks().setColorLocked(false);
                s2l.getLocks().setStrobeDisabled(false);
                s2l.setInputGain(1.0);
                s2l.resetEnergyThresholds();

                ProjectData loaded = new ProjectStorageService().loadProject(projectFile);
                window.applyProjectData(loaded);

                assertThat(s2l.getSelectedAudioSource()).isEqualTo("Line-In");
                assertThat(s2l.getLocks().isColorLocked()).isTrue();
                assertThat(s2l.getLocks().isMovementLocked()).isFalse();
                assertThat(s2l.getLocks().isStrobeDisabled()).isTrue();
                assertThat(s2l.getInputGain()).isCloseTo(2.4, org.assertj.core.data.Offset.offset(1e-6));
                assertThat(s2l.getEnergyThresholds().quietMax()).isCloseTo(0.24, org.assertj.core.data.Offset.offset(1e-6));
                assertThat(s2l.getEnergyThresholds().kickMinPeak()).isCloseTo(0.42, org.assertj.core.data.Offset.offset(1e-6));
                assertThat(s2l.getEnergyThresholds().kickToMidRatio()).isCloseTo(2.10, org.assertj.core.data.Offset.offset(1e-6));
                assertThat(s2l.getEnergyThresholds().peakMinEnergy()).isCloseTo(0.72, org.assertj.core.data.Offset.offset(1e-6));
                assertThat(s2l.getEnergyThresholds().peakRelativeRatio()).isCloseTo(1.55, org.assertj.core.data.Offset.offset(1e-6));

                var restoredGroups = explorer.getItemsInFolder(de.exit.jdmx.service.ProjectExplorerService.FOLDER_GROUPS_ID);
                assertThat(restoredGroups).hasSize(1);
                var rg = restoredGroups.get(0);
                assertThat(rg.isSound2LightEnabled()).isFalse();
                assertThat(rg.getSound2LightProfile().colorRole()).isEqualTo(de.exit.sound2light.api.GroupProfile.ColorRole.ACCENT);
                assertThat(rg.getSound2LightProfile().dimmerMode()).isEqualTo(de.exit.sound2light.api.GroupProfile.DimmerMode.BEAT_PULSE);
                assertThat(rg.getSound2LightProfile().invertPan()).isTrue();
                assertThat(rg.getSound2LightProfile().invertTilt()).isFalse();
                assertThat(rg.getSound2LightProfile().phaseOffsetDeg()).isEqualTo(180.0);
                assertThat(rg.getSound2LightProfile().allowStrobe()).isFalse();
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                testLatch.countDown();
            }
        });

        assertThat(testLatch.await(5, TimeUnit.SECONDS)).isTrue();
        if (failure.get() != null) {
            throw new AssertionError(failure.get());
        }
    }
}
