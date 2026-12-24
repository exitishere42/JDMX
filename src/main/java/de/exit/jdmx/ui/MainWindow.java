package de.exit.jdmx.ui;

import de.exit.jdmx.core.model.ChaserDefinition;
import de.exit.jdmx.core.model.ChaserDirection;
import de.exit.jdmx.core.model.ChaserStep;
import de.exit.jdmx.core.model.ExplorerItem;
import de.exit.jdmx.core.model.ExplorerItemType;
import de.exit.jdmx.core.model.FixtureDefinition;
import de.exit.jdmx.core.model.DmxMode;
import de.exit.jdmx.core.model.FixtureInstance;
import de.exit.jdmx.core.model.SceneDefinition;
import de.exit.jdmx.core.model.UniverseConfig;
import de.exit.jdmx.core.project.model.ChaserDataDto;
import de.exit.jdmx.core.project.model.ChaserStepDto;
import de.exit.jdmx.core.project.model.FixtureDataDto;
import de.exit.jdmx.core.project.model.GroupDataDto;
import de.exit.jdmx.core.project.model.ProjectData;
import de.exit.jdmx.core.project.model.Sound2LightDataDto;
import de.exit.jdmx.core.project.model.SceneDataDto;
import de.exit.jdmx.core.project.model.SettingsDataDto;
import de.exit.jdmx.core.project.model.TimelineDataDto;
import de.exit.jdmx.core.project.model.UniverseDataDto;
import de.exit.jdmx.service.DmxService;
import de.exit.jdmx.service.MidiInputService;
import de.exit.jdmx.service.ProjectStorageService;
import de.exit.jdmx.service.ProjectExplorerService;
import de.exit.jdmx.service.SettingsService;
import de.exit.jdmx.service.ShortcutAction;
import de.exit.jdmx.service.FixtureLibraryService;
import de.exit.jdmx.service.HardwareDiscoveryService;
import de.exit.jdmx.service.ShortcutService;
import de.exit.jdmx.service.DisplayScaleDetector;
import de.exit.jdmx.service.TempoService;
import de.exit.jdmx.service.TimelineService;
import de.exit.jdmx.core.model.MatrixButtonDefinition;
import de.exit.jdmx.core.model.MatrixTargetType;
import de.exit.jdmx.core.model.MatrixTriggerMode;
import de.exit.jdmx.core.project.model.MatrixButtonDataDto;
import de.exit.jdmx.service.MatrixService;
import de.exit.jdmx.service.UndoRedoService;
import de.exit.jdmx.service.support.SupportService;
import de.exit.jdmx.ui.desk.LightDeskWorkspaceView;
import de.exit.jdmx.ui.dialog.AboutUpdateDialog;
import de.exit.jdmx.ui.dialog.FixturePatchDialog;
import de.exit.jdmx.ui.dialog.SettingsDialog;
import de.exit.jdmx.ui.dialog.SupportDialog;
import de.exit.jdmx.ui.icon.LucideIcon;
import de.exit.jdmx.ui.io.IOWorkspaceView;
import de.exit.jdmx.ui.io.UniversePatchTable;
import de.exit.jdmx.ui.matrix.MatrixWorkspaceView;
import de.exit.jdmx.ui.stage.StageFixtureNode;
import de.exit.jdmx.ui.stage.StageCanvasView;
import de.exit.jdmx.ui.stage.StageWorkspaceView;
import de.exit.jdmx.ui.timeline.ShowTimelineWorkspaceView;
import de.exit.jdmx.ui.theme.StudioTheme;
import javafx.animation.FadeTransition;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.paint.Color;
import javafx.stage.FileChooser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.transform.Scale;
import javafx.util.Duration;

/**
 * Das primäre Hauptfenster (Main View) der JDMX Lichtsteuerungs-Suite.
 * <p>
 * Beherbergt die allumfassende All-in-One {@link HeaderBar} im oberen Bereich,
 * den dynamisch umschaltbaren Arbeitsbereich (Viewport) für die 5 Workspace-Tabs
 * sowie die In-App Modal Overlay Schicht für dialogbasierte Interaktionen ("Fenster im Fenster").
 * </p>
 */
public class MainWindow extends StackPane {

    private static final Logger log = LoggerFactory.getLogger(MainWindow.class);

    /** Der primäre Inhaltsbereich mit HeaderBar und Viewport. */
    private final BorderPane contentPane;

    /** Die obere All-in-One Kopfzeile. */
    private final HeaderBar headerBar;

    /** Der zentrale Viewport-Container für die Tab-Inhalte. */
    private final StackPane viewport;

    /** Die 5 Ansichten für die Workspace-Tabs. */
    private final Node[] tabViews = new Node[5];

    /** In-App Modal Overlay Schicht (Halbtransparenter Schleier für Dialoge). */
    private final StackPane overlayPane;

    /** HUD-Container für schnelle, unaufdringliche Status-Benachrichtigungen (z. B. Vollbild). */
    private final StackPane hudPane;

    /** Skalierbarer Root-Layer für Virtual Viewport (Content, Modale Dialoge, HUD). */
    private final StackPane scalableRoot;

    /** Scale-Transformation für dynamische UI-Skalierung. */
    private final Scale scaleTransform = new Scale(1.0, 1.0, 0, 0);

    /** Zentraler Shortcut-Service für konfigurierbare Tastaturkürzel. */
    private final ShortcutService shortcutService;

    /** Zentraler Einstellungs-Service für Anwendungs- und Profileinstellungen. */
    private final SettingsService settingsService = new SettingsService();

    /** Service zur Projekt-Persistierung (*.jdmx). */
    private final ProjectStorageService projectStorageService = new ProjectStorageService();

    /** Dienst zur Verwaltung von Undo- und Redo-Schritten. */
    private final UndoRedoService undoRedoService = new UndoRedoService();

    /** Zentraler Support- und Feedback-Dienst. */
    private final SupportService supportService = new SupportService();

    /** Aktuelle Projektdatei (default.jdmx oder geladene/gespeicherte Datei). */
    private File currentProjectFile;

    /** Referenz auf den Stage-Workspace (Tab 1). */
    private StageWorkspaceView stageWorkspaceView;

    /** Referenz auf den LightDesk-Workspace (Tab 2). */
    private LightDeskWorkspaceView lightDeskWorkspaceView;

    /** Referenz auf den Button-Matrix-Workspace (Tab 3). */
    private MatrixWorkspaceView matrixWorkspaceView;

    /** Zentraler Service für die Button Matrix. */
    private MatrixService matrixService;

    /** Referenz auf den Show-Timeline-Workspace (Tab 4). */
    private ShowTimelineWorkspaceView showTimelineWorkspaceView;

    /** Referenz auf den IO-Workspace (Tab 5). */
    private IOWorkspaceView ioWorkspaceView;

    /** Aktuell ausgewählter Tab-Index zur zuverlässigen Erkennung von Tab-Wechseln. */
    private int currentActiveTabIndex = 0;

    /** Scheinwerfer-Bibliothek (vorinstallierte Standardgeräte und importierte Profile). */
    private final FixtureLibraryService fixtureLibraryService;

    /** Zentraler DMX- und Art-Net-Service der Core-Schicht. */
    private final DmxService dmxService;

    /** Zentraler Master-Tempo- und Beat-Clock-Service. */
    private final TempoService tempoService = new TempoService();

    /**
     * Erstellt das Hauptfenster und initialisiert alle Basis-Komponenten.
     */
    public MainWindow() {
        this(new ShortcutService(), new DmxService());
    }

    /**
     * Erstellt das Hauptfenster mit einem spezifischen ShortcutService.
     */
    public MainWindow(ShortcutService shortcutService) {
        this(shortcutService, new DmxService());
    }

    /**
     * Erstellt das Hauptfenster mit ShortcutService und DmxService.
     *
     * @param shortcutService Shortcut-Dienst
     * @param dmxService      DMX- und Art-Net-Dienst
     */
    public MainWindow(ShortcutService shortcutService, DmxService dmxService) {
        this.shortcutService = Objects.requireNonNull(shortcutService, "shortcutService must not be null");
        this.dmxService = Objects.requireNonNull(dmxService, "dmxService must not be null");
        this.fixtureLibraryService = new FixtureLibraryService();
        getStyleClass().add("main-window");

        this.contentPane = new BorderPane();

        // 1. All-in-One HeaderBar oben verankern
        this.headerBar = new HeaderBar();
        contentPane.setTop(headerBar);

        // 2. Zentraler Viewport
        this.viewport = new StackPane();
        viewport.getStyleClass().add("main-viewport");
        contentPane.setCenter(viewport);

        // 3. Tab-Inhalte initialisieren
        initTabViews();

        // 4. Modal Overlay Schicht vorbereiten
        this.overlayPane = new StackPane();
        overlayPane.setVisible(false);
        overlayPane.setManaged(false);
        overlayPane.getStyleClass().add("modal-overlay-scrim");
        overlayPane.setAlignment(Pos.CENTER);
        overlayPane.setOnMouseClicked(e -> {
            if (e.getTarget() == overlayPane) {
                hideOverlay();
            }
        });

        // 5. Schnelles HUD-Overlay (Vollbild / Status)
        this.hudPane = new StackPane();
        hudPane.setPickOnBounds(false);
        hudPane.setAlignment(Pos.CENTER);

        // 6. Globale Einstellungen für den App-Start laden
        settingsService.loadGlobalSettings(shortcutService);
        if (supportService != null) {
            supportService.setBotConfig(settingsService.getDiscordBotToken(), settingsService.getDiscordRecipientUserId());
        }

        // 7. Virtual Viewport: Skalierbarer Root-Container für randlose UI-Skalierung
        this.scalableRoot = new StackPane();
        scalableRoot.getStyleClass().add("scalable-root");
        scalableRoot.getChildren().addAll(contentPane, overlayPane, hudPane);
        scalableRoot.getTransforms().add(scaleTransform);

        getChildren().add(scalableRoot);

        // UI-Scale Listener registrieren
        settingsService.addUiScaleListener(this::applyUiScale);
        applyUiScale(settingsService.getUiScale());

        // Stage-Initialisierung für sauberes Fullscreen-Handling
        sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) {
                newScene.windowProperty().addListener((wObs, oldWin, newWin) -> {
                    if (newWin instanceof javafx.stage.Stage stage) {
                        stage.setFullScreenExitHint("");
                        stage.setFullScreenExitKeyCombination(javafx.scene.input.KeyCombination.NO_MATCH);
                        stage.setOnCloseRequest(e -> {
                            if (currentProjectFile != null) {
                                autoSave();
                            }
                            shutdown();
                        });
                        stage.fullScreenProperty().addListener((fObs, wasFull, isFull) -> {
                            if (Boolean.TRUE.equals(isFull)) {
                                showFullscreenHint();
                            } else {
                                hudPane.getChildren().clear();
                            }
                        });
                    }
                });
            }
        });

        // 6. Header-Events verdrahten
        headerBar.setOnTabChange(this::switchToTab);
        headerBar.setOnBlackout(active -> {
            if (active) {
                dmxService.blackout();
            }
        });
        headerBar.setOnStopAll(() -> {
            dmxService.blackout();
            if (matrixService != null) {
                matrixService.stopAll();
            }
            if (matrixWorkspaceView != null) {
                matrixWorkspaceView.resetAllFadersAndEncoders();
            }
        });

        // Live DMX-Übertragungsrate an Header-Pill koppeln
        dmxService.setOnRateUpdated(rate -> javafx.application.Platform.runLater(() -> headerBar.setDmxRate(rate)));

        // Master-Tempo (Tap-Tempo Button, Rechtsklick-Numpad, Live-Beat-Blinken & Chaser-Sync) verdrahten
        headerBar.setOnTapTempo(tempoService::tap);
        headerBar.setOnManualBpmChange(tempoService::setMasterBpm);
        headerBar.setBpm(tempoService.getMasterBpm());
        tempoService.addBpmChangeListener(newBpm -> Platform.runLater(() -> headerBar.setBpm(newBpm)));
        tempoService.addBeatListener(() -> Platform.runLater(headerBar::triggerBeatPulse));
        if (stageWorkspaceView != null) {
            stageWorkspaceView.getChaserService().setTempoService(tempoService);
        }

        // Brand Action-Menü Events
        headerBar.getActionMenu().setOnAction("new_project", this::newProject);
        headerBar.getActionMenu().setOnAction("open_file", this::handleOpenProject);
        headerBar.getActionMenu().setOnAction("save", this::handleSaveProject);
        headerBar.getActionMenu().setOnAction("save_as", this::handleSaveAsProject);
        headerBar.getActionMenu().setOnAction("fullscreen", this::toggleFullscreen);

        headerBar.getActionMenu().setOnAction("settings", () -> {
            SettingsDialog.show(this);
        });

        headerBar.getActionMenu().setOnAction("check_updates", () -> {
            AboutUpdateDialog.show(this);
        });

        headerBar.getActionMenu().setOnAction("support", () -> {
            SupportDialog.show(this);
        });

        // Undo & Redo Verwaltung und Synchronisation mit Kopfzeile und Aktionsmenü
        headerBar.setOnUndo(this::undo);
        headerBar.setOnRedo(this::redo);
        headerBar.getActionMenu().setOnAction("undo", this::undo);
        headerBar.getActionMenu().setOnAction("redo", this::redo);
        undoRedoService.addChangeListener(() -> {
            javafx.application.Platform.runLater(() -> {
                headerBar.updateUndoRedoState(undoRedoService.canUndo(), undoRedoService.canRedo());
            });
        });

        // 7. Globale Tastenkürzel und Overlay-Steuerung
        addEventFilter(KeyEvent.KEY_PRESSED, this::handleGlobalKeyEvent);

        // Initialen Tab anzeigen (Tab 0 = Stage & Fixtures)
        switchToTab(0);

        // Initiales leeres Projekt starten (ohne default.jdmx)
        newProject();
    }

    /**
     * Blendet einen modalen In-App-Dialog über der Arbeitsfläche ein.
     *
     * @param modalContent Die anzuzeigende Dialog-Karte
     */
    public void showOverlay(Node modalContent) {
        overlayPane.getChildren().setAll(modalContent);
        overlayPane.setVisible(true);
        overlayPane.setManaged(true);

        modalContent.setOpacity(0);
        FadeTransition ft = new FadeTransition(Duration.millis(140), modalContent);
        ft.setFromValue(0.0);
        ft.setToValue(1.0);
        ft.play();
    }

    /**
     * Schließt das aktive Modal-Overlay und gibt die Arbeitsfläche frei.
     */
    public void hideOverlay() {
        overlayPane.setVisible(false);
        overlayPane.setManaged(false);
        overlayPane.getChildren().clear();
    }

    /**
     * Prüft, ob aktuell ein Modal-Overlay eingeblendet ist.
     */
    public boolean isOverlayShowing() {
        return overlayPane.isVisible();
    }

    /**
     * Liefert die obere Header-Bar.
     */
    public HeaderBar getHeaderBar() {
        return headerBar;
    }

    /**
     * Initialisiert die 5 Workspace-Tabs.
     */
    private void initTabViews() {
        this.stageWorkspaceView = new StageWorkspaceView(dmxService);
        stageWorkspaceView.getProjectExplorerView().setMainWindow(this);
        stageWorkspaceView.getProjectExplorerView().getAddMenu().setOnAction("fixture", () -> {
            FixturePatchDialog.show(this, fixtureLibraryService, stageWorkspaceView.getExplorerService(), stageWorkspaceView.getStageCanvasView());
        });
        stageWorkspaceView.getStageCanvasView().setOnFixtureMoveStarted(this::recordUndoSnapshot);
        stageWorkspaceView.getStageCanvasView().setOnFixtureMoved((item, pt) -> autoSave());
        stageWorkspaceView.getStageCanvasView().setOnFixturePlaced((item, pt) -> autoSave());
        stageWorkspaceView.getStageCanvasView().setOnFixturesDeleted(() -> {
            recordUndoSnapshot();
            autoSave();
        });
        tabViews[0] = stageWorkspaceView;

        this.lightDeskWorkspaceView = new LightDeskWorkspaceView(dmxService, stageWorkspaceView.getExplorerService(), settingsService);
        tabViews[1] = lightDeskWorkspaceView;

        this.matrixService = new MatrixService(dmxService, stageWorkspaceView.getSceneService(), stageWorkspaceView.getChaserService());
        this.matrixWorkspaceView = new MatrixWorkspaceView(matrixService, stageWorkspaceView.getExplorerService(), stageWorkspaceView.getSceneService(), stageWorkspaceView.getChaserService());
        this.matrixWorkspaceView.bindSound2Light(dmxService, stageWorkspaceView.getExplorerService());
        this.matrixWorkspaceView.setOverlayHandlers(this::showOverlay, this::hideOverlay);
        matrixWorkspaceView.getProjectExplorerView().setMainWindow(this);
        tabViews[2] = matrixWorkspaceView;

        this.showTimelineWorkspaceView = new ShowTimelineWorkspaceView(
                new TimelineService(),
                stageWorkspaceView.getExplorerService(),
                stageWorkspaceView.getSceneService()
        );
        showTimelineWorkspaceView.getTimelineService().addChangeListener(() -> {
            if (!applyingProjectData && !showTimelineWorkspaceView.getTimelineService().isPlaying()) {
                autoSave();
            }
        });
        showTimelineWorkspaceView.getTimelineService().setOnActiveSongBpmChanged(tempoService::setMasterBpm);
        tabViews[3] = showTimelineWorkspaceView;

        this.ioWorkspaceView = new IOWorkspaceView(new HardwareDiscoveryService(), this);
        ioWorkspaceView.getPatchTable().setOnConfigChanged(this::autoSave);
        matrixWorkspaceView.getMidiInputService().addSignalListener(eventText ->
                ioWorkspaceView.getInterfaceManagerView().getMidiCard().notifyMidiSignal(eventText));
        tabViews[4] = ioWorkspaceView;
    }

    public DmxService getDmxService() {
        return dmxService;
    }

    /**
     * Beendet alle Hintergrunddienste, Audio-Wiedergabe, MIDI-Eingänge und den DMX-Loop sauber.
     */
    public void shutdown() {
        try {
            if (tempoService != null) {
                tempoService.close();
            }
        } catch (Exception ignored) {
        }
        try {
            if (showTimelineWorkspaceView != null && showTimelineWorkspaceView.getTimelineService() != null) {
                showTimelineWorkspaceView.getTimelineService().stopPlayback();
            }
        } catch (Exception ignored) {
        }
        try {
            if (matrixWorkspaceView != null && matrixWorkspaceView.getMidiInputService() != null) {
                matrixWorkspaceView.getMidiInputService().stopListening();
            }
        } catch (Exception ignored) {
        }
        try {
            if (dmxService != null) {
                dmxService.close();
            }
        } catch (Exception ignored) {
        }
    }

    public StageWorkspaceView getStageWorkspaceView() {
        return stageWorkspaceView;
    }

    public LightDeskWorkspaceView getLightDeskWorkspaceView() {
        return lightDeskWorkspaceView;
    }

    public ShowTimelineWorkspaceView getShowTimelineWorkspaceView() {
        return showTimelineWorkspaceView;
    }

    public FixtureLibraryService getFixtureLibraryService() {
        return fixtureLibraryService;
    }

    /**
     * Schaltet den zentralen Viewport auf den gewünschten Tab um.
     *
     * @param index Tab-Index (0 bis 4)
     */
    public void switchToTab(int index) {
        if (index >= 0 && index < tabViews.length) {
            int previousTab = this.currentActiveTabIndex;
            this.currentActiveTabIndex = index;
            // 1. Divider- und Breiten-Position des Project Explorers aus dem vorherigen Tab auslesen
            double sourceDivider = -1.0;
            if (previousTab == 0 && stageWorkspaceView != null) {
                sourceDivider = stageWorkspaceView.getHorizontalDividerPosition();
            } else if (previousTab == 2 && matrixWorkspaceView != null) {
                sourceDivider = matrixWorkspaceView.getHorizontalDividerPosition();
            } else if (previousTab == 3 && showTimelineWorkspaceView != null) {
                sourceDivider = showTimelineWorkspaceView.getHorizontalDividerPosition();
            } else if (stageWorkspaceView != null) {
                sourceDivider = stageWorkspaceView.getHorizontalDividerPosition();
            }

            final double targetDivider = sourceDivider > 0.0 ? sourceDivider : StageWorkspaceView.DEFAULT_HORIZONTAL_RATIO;

            // 2. Synchronisation der Explorer-Breite auf den Ziel-Tab anwenden
            if (index == 3 && showTimelineWorkspaceView != null) {
                showTimelineWorkspaceView.setHorizontalDividerPosition(targetDivider);
                if (stageWorkspaceView != null && stageWorkspaceView.getProjectExplorerView().getWidth() > 0) {
                    showTimelineWorkspaceView.getExplorerView().setPrefWidth(stageWorkspaceView.getProjectExplorerView().getWidth());
                }
            } else if (index == 0 && stageWorkspaceView != null) {
                stageWorkspaceView.setHorizontalDividerPosition(targetDivider);
                if (showTimelineWorkspaceView != null && previousTab == 3 && showTimelineWorkspaceView.getExplorerView().getWidth() > 0) {
                    stageWorkspaceView.getProjectExplorerView().setPrefWidth(showTimelineWorkspaceView.getExplorerView().getWidth());
                }
            } else if (index == 2 && matrixWorkspaceView != null) {
                matrixWorkspaceView.setHorizontalDividerPosition(targetDivider);
            }

            // 3. Einklapp-Zustand zwischen Stage und Matrix synchronisieren
            if (index == 2 && matrixWorkspaceView != null && stageWorkspaceView != null) {
                if (stageWorkspaceView.isProjectExplorerCollapsed() != matrixWorkspaceView.isExplorerCollapsed()) {
                    matrixWorkspaceView.toggleProjectExplorer();
                }
            } else if (index == 0 && stageWorkspaceView != null && matrixWorkspaceView != null) {
                if (matrixWorkspaceView.isExplorerCollapsed() != stageWorkspaceView.isProjectExplorerCollapsed()) {
                    stageWorkspaceView.toggleProjectExplorer();
                }
            }

            // 4. Viewport umschalten
            viewport.getChildren().clear();
            viewport.getChildren().add(tabViews[index]);
            headerBar.setActiveTab(index);
        }
    }

    /**
     * Schaltet den Vollbildmodus des Anwendungsfensters um.
     * Beim Aktivieren wird JavaFX-seitig der träge 5s-Hinweis unterdrückt
     * und stattdessen die authentische Meldung schnell ein- und ausgeblendet (~1s).
     */
    public void toggleFullscreen() {
        if (getScene() != null && getScene().getWindow() instanceof javafx.stage.Stage stage) {
            stage.setFullScreenExitHint("");
            stage.setFullScreenExitKeyCombination(javafx.scene.input.KeyCombination.NO_MATCH);

            boolean newState = !stage.isFullScreen();
            stage.setFullScreen(newState);

            if (newState) {
                showFullscreenHint();
            } else {
                hudPane.getChildren().clear();
            }
        }
    }

    /**
     * Zeigt die Vollbild-Meldung ("Drücken Sie ESC, um den Vollbildmodus zu verlassen")
     * zentriert an, blendet sie aber deutlich schneller aus (~1s statt 5s im JavaFX-Standard).
     */
    public void showFullscreenHint() {
        headerBar.showStatus("Drücke ESC zum Verlassen", "maximize", Color.web("#38BDF8"), Duration.millis(3000));
    }

    /**
     * Zeigt eine unaufdringliche Status-Meldung im Header-Statusbereich an.
     *
     * @param message Der anzuzeigende Hinweistext
     */
    public void showHudNotification(String message) {
        if (message == null || message.isBlank()) {
            return;
        }

        String lower = message.toLowerCase();
        String iconName = "info";
        Color iconColor = Color.web("#E5E7EB");

        if (lower.contains("gespeichert")) {
            iconName = "check";
            iconColor = Color.web("#34D399"); // Grün
        } else if (lower.contains("geladen")) {
            iconName = "folder-open";
            iconColor = Color.web("#60A5FA"); // Blau
        } else if (lower.contains("erstellt")) {
            iconName = "file-plus";
            iconColor = Color.web("#FBBF24"); // Amber
        } else if (lower.contains("fehler")) {
            iconName = "alert-triangle";
            iconColor = Color.web("#F87171"); // Rot
        } else if (lower.contains("rückgängig")) {
            iconName = "undo-2";
            iconColor = Color.web("#A855F7"); // Violett / Purple
        } else if (lower.contains("wiederholen")) {
            iconName = "redo-2";
            iconColor = Color.web("#EC4899"); // Pink
        }

        headerBar.showStatus(message, iconName, iconColor, Duration.millis(2500));
    }

    /**
     * Setzt alle Services und Puffer (Szenen, Chaser, Scheinwerfer, DMX-Kanäle, Undo-Stack)
     * vollständig und rückstandslos zurück.
     */
    public void resetProjectState() {
        if (stageWorkspaceView != null) {
            if (stageWorkspaceView.getChaserService() != null) {
                stageWorkspaceView.getChaserService().clearChasers();
            }
            if (stageWorkspaceView.getSceneService() != null) {
                stageWorkspaceView.getSceneService().clearScenes();
            }
            stageWorkspaceView.getStageCanvasView().clearFixtures();
            stageWorkspaceView.getExplorerService().clearItems();
        }
        if (dmxService != null) {
            dmxService.blackout();
        }
        if (matrixService != null) {
            matrixService.clearAllButtons();
        }
        if (matrixWorkspaceView != null) {
            matrixWorkspaceView.clearAllControls();
        }
        if (showTimelineWorkspaceView != null) {
            showTimelineWorkspaceView.getTimelineService().resetTimeline();
        }
        if (undoRedoService != null) {
            undoRedoService.clear();
        }
        // Hinweis: Einstellungen (Sprache, UI-Scale, Shortcuts) werden bei neuem Projekt bewusst
        // beibehalten, damit die bevorzugte Arbeitsumgebung des Nutzers nicht verloren geht.
    }

    /**
     * Speichert das Projekt automatisch und geräuschlos im Hintergrund.
     * <p>
     * Ist dem aktuellen Projekt noch keine Datei zugeordnet (unbenannt),
     * findet kein Schreibvorgang statt (keine automatische default.jdmx).
     * </p>
     */
    public void autoSave() {
        if (currentProjectFile == null) {
            return;
        }
        saveProjectSilently(currentProjectFile);
    }

    /**
     * Schreibt die aktuellen Projektdaten ohne UI-Hinweis in eine Datei.
     *
     * @param file Zieldatei
     */
    public void saveProjectSilently(File file) {
        if (file == null) {
            return;
        }
        try {
            ProjectData data = buildCurrentProjectData();
            projectStorageService.saveProject(data, file);
            this.currentProjectFile = file;
        } catch (Exception ex) {
            log.warn("Fehler beim Speichern des Projekts nach " + file.getAbsolutePath(), ex);
        }
    }

    /**
     * Speichert das aktuelle Projekt (Strg+S). Wenn noch kein Dateiname existiert,
     * wird der Nutzer per 'Speichern unter...'-Dialog zur Namens- und Pfadwahl aufgefordert.
     */
    public void handleSaveProject() {
        if (currentProjectFile != null) {
            saveCurrentProject(currentProjectFile);
        } else {
            handleSaveAsProject();
        }
    }

    /**
     * Speichert das Projekt in die angegebene Datei, aktualisiert den Fenstertitel
     * und zeigt eine Bestätigung im HUD an.
     *
     * @param file Zieldatei
     */
    public void saveCurrentProject(File file) {
        saveProjectSilently(file);
        this.currentProjectFile = file;
        updateWindowTitle();
        showHudNotification("Projekt gespeichert: " + file.getName());
    }

    /**
     * Lädt ein Projekt aus einer Datei und aktualisiert die Benutzeroberfläche.
     * Vor dem Laden werden alte Szenen, Chaser und Scheinwerfer restlos bereinigt.
     *
     * @param file Zu ladende Projektdatei
     */
    public void loadProject(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        try {
            resetProjectState();
            ProjectData data = projectStorageService.loadProject(file);
            applyProjectData(data);
            this.currentProjectFile = file;
            updateWindowTitle();
            showHudNotification("Projekt geladen: " + file.getName());
        } catch (Exception ex) {
            log.error("Fehler beim Laden von " + file.getAbsolutePath(), ex);
            de.exit.jdmx.core.log.AppLogger.error("Fehler beim Laden von " + file.getAbsolutePath(), ex);
            showHudNotification("Fehler beim Laden!");
        }
    }

    /**
     * Setzt die Universen und die Bühne auf ein leeres Neu-Projekt zurück (currentProjectFile = null).
     */
    public void newProject() {
        resetProjectState();
        for (int i = 0; i < 4; i++) {
            UniverseConfig defaultCfg = UniverseConfig.defaultFor(i);
            dmxService.setUniverseConfig(i, defaultCfg);
            if (ioWorkspaceView != null) {
                List<UniversePatchTable.UniverseRow> rows = ioWorkspaceView.getPatchTable().getUniverseRows();
                if (i < rows.size()) {
                    UniversePatchTable.UniverseRow row = rows.get(i);
                    row.setConfig(defaultCfg);
                    row.getInputDropdown().selectItem(defaultCfg.inputSource());
                    row.getOutputDropdown().selectItem(defaultCfg.outputTarget());
                }
            }
        }
        this.currentProjectFile = null;
        updateWindowTitle();
        showHudNotification("Neues Projekt erstellt");
    }

    public void handleSaveAsProject() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Projekt speichern unter...");
        File initialDir = (currentProjectFile != null && currentProjectFile.getParentFile() != null && currentProjectFile.getParentFile().exists())
                ? currentProjectFile.getParentFile()
                : projectStorageService.getProjectsDirectory();
        if (initialDir.exists()) {
            chooser.setInitialDirectory(initialDir);
        }
        if (currentProjectFile != null) {
            chooser.setInitialFileName(currentProjectFile.getName());
        }
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JDMX Projekt (*.jdmx)", "*.jdmx"));
        File chosen = chooser.showSaveDialog(getScene() != null ? getScene().getWindow() : null);
        if (chosen != null) {
            if (!chosen.getName().toLowerCase().endsWith(".jdmx")) {
                chosen = new File(chosen.getParentFile(), chosen.getName() + ".jdmx");
            }
            saveCurrentProject(chosen);
        }
    }

    public void handleOpenProject() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Projekt öffnen...");
        File initialDir = (currentProjectFile != null && currentProjectFile.getParentFile() != null && currentProjectFile.getParentFile().exists())
                ? currentProjectFile.getParentFile()
                : projectStorageService.getProjectsDirectory();
        if (initialDir.exists()) {
            chooser.setInitialDirectory(initialDir);
        }
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("JDMX Projekt (*.jdmx)", "*.jdmx"));
        File chosen = chooser.showOpenDialog(getScene() != null ? getScene().getWindow() : null);
        if (chosen != null) {
            loadProject(chosen);
        }
    }

    /**
     * Synchronisiert den Titel des Hauptfensters mit dem aktuellen Projektnamen.
     */
    public void updateWindowTitle() {
        if (getScene() != null && getScene().getWindow() instanceof javafx.stage.Stage stage) {
            if (currentProjectFile != null) {
                stage.setTitle("jdmx - " + currentProjectFile.getName());
            } else {
                stage.setTitle(de.exit.jdmx.JdmxApplication.APP_TITLE);
            }
        }
    }

    /**
     * Liefert die aktuell geöffnete/gespeicherte Projektdatei oder {@code null},
     * wenn das Projekt noch unbenannt ist.
     */
    public File getCurrentProjectFile() {
        return currentProjectFile;
    }

    /**
     * Liefert den Projekt-Storage-Service.
     */
    public ProjectStorageService getProjectStorageService() {
        return projectStorageService;
    }

    /**
     * Erstellt ein Snapshot-Projektmodell aus dem aktuellen Systemzustand.
     *
     * @return Vollständige Projektdaten
     */
    public ProjectData buildCurrentProjectData() {
        List<UniverseDataDto> universes = new ArrayList<>();
        if (ioWorkspaceView != null) {
            for (UniversePatchTable.UniverseRow row : ioWorkspaceView.getPatchTable().getUniverseRows()) {
                UniverseConfig cfg = row.getConfig();
                String in = row.getInputDropdown().getSelectedItem();
                String out = row.getOutputDropdown().getSelectedItem();
                universes.add(UniverseDataDto.of(
                        row.getUniverseIndex(),
                        in != null ? in : cfg.inputSource(),
                        out != null ? out : cfg.outputTarget(),
                        cfg.artNetIp(),
                        cfg.artNetUniverse(),
                        cfg.artNetSubnet(),
                        cfg.artNetNet()
                ));
            }
        } else {
            for (int i = 0; i < 4; i++) {
                UniverseConfig cfg = dmxService.getUniverseConfig(i);
                universes.add(UniverseDataDto.of(
                        i,
                        cfg.inputSource(),
                        cfg.outputTarget(),
                        cfg.artNetIp(),
                        cfg.artNetUniverse(),
                        cfg.artNetSubnet(),
                        cfg.artNetNet()
                ));
            }
        }

        List<FixtureDataDto> fixtures = new ArrayList<>();
        if (stageWorkspaceView != null) {
            for (StageFixtureNode node : stageWorkspaceView.getStageCanvasView().getPlacedFixtures()) {
                ExplorerItem item = node.getItem();
                FixtureInstance inst = item != null ? item.getFixtureInstance() : null;
                if (inst != null) {
                    fixtures.add(new FixtureDataDto(
                            item.getId(),
                            item.getName(),
                            inst.getDefinition() != null ? inst.getDefinition().getId() : "",
                            inst.getDefinition() != null ? inst.getDefinition().getManufacturer() : "",
                            inst.getDefinition() != null ? inst.getDefinition().getModel() : "",
                            inst.getActiveMode() != null ? inst.getActiveMode().getName() : "",
                            inst.getUniverse(),
                            inst.getStartAddress(),
                            node.getLayoutX(),
                            node.getLayoutY()
                    ));
                }
            }
        }

        List<GroupDataDto> groupDtos = new ArrayList<>();
        if (stageWorkspaceView != null) {
            for (ExplorerItem groupItem : stageWorkspaceView.getExplorerService().getItemsInFolder(ProjectExplorerService.FOLDER_GROUPS_ID)) {
                de.exit.sound2light.api.GroupProfile gp = groupItem.getSound2LightProfile();
                groupDtos.add(new GroupDataDto(
                        groupItem.getId(),
                        groupItem.getName(),
                        groupItem.getMemberFixtureIds(),
                        groupItem.isSound2LightEnabled(),
                        gp.colorRole().name(),
                        gp.dimmerMode().name(),
                        gp.invertPan(),
                        gp.invertTilt(),
                        gp.phaseOffsetDeg(),
                        gp.allowStrobe()
                ));
            }
        }

        List<SceneDataDto> sceneDtos = new ArrayList<>();
        if (stageWorkspaceView != null && stageWorkspaceView.getSceneService() != null) {
            for (SceneDefinition scene : stageWorkspaceView.getSceneService().getAllScenes()) {
                sceneDtos.add(new SceneDataDto(
                        scene.getId(),
                        scene.getName(),
                        scene.getDefaultFadeTimeMs(),
                        scene.getChannelValues()
                ));
            }
        }

        List<ChaserDataDto> chaserDtos = new ArrayList<>();
        if (stageWorkspaceView != null && stageWorkspaceView.getChaserService() != null) {
            for (ChaserDefinition chaser : stageWorkspaceView.getChaserService().getAllChasers()) {
                List<ChaserStepDto> stepDtos = new ArrayList<>();
                if (chaser.getSteps() != null) {
                    for (ChaserStep step : chaser.getSteps()) {
                        stepDtos.add(new ChaserStepDto(step.getStepId(), step.getSceneId(), step.getHoldTimeMs(), step.getFadeTimeMs()));
                    }
                }
                chaserDtos.add(new ChaserDataDto(
                        chaser.getId(),
                        chaser.getName(),
                        chaser.getBpm(),
                        chaser.getDirection() != null ? chaser.getDirection().name() : ChaserDirection.FORWARD.name(),
                        stepDtos
                ));
            }
        }

        List<MatrixButtonDataDto> matrixButtonDtos = new ArrayList<>();
        if (matrixService != null) {
            int cols = matrixWorkspaceView != null ? matrixWorkspaceView.getCols() : matrixService.getGrid().getCols();
            java.util.Map<Integer, String> faderAnchorsBySlot = new java.util.HashMap<>();
            java.util.Map<Integer, String> encoderAnchorsBySlot = new java.util.HashMap<>();
            java.util.Map<Integer, String> sound2LightAnchorsBySlot = new java.util.HashMap<>();
            if (matrixWorkspaceView != null) {
                for (String anchor : matrixWorkspaceView.getFaderAnchors()) {
                    String[] parts = anchor.split(",");
                    if (parts.length == 2) {
                        int topRow = Integer.parseInt(parts[0]);
                        int col = Integer.parseInt(parts[1]);
                        int slotIdx = (topRow + 1) * cols + col;
                        faderAnchorsBySlot.put(slotIdx, anchor);
                    }
                }
                for (String anchor : matrixWorkspaceView.getEncoderAnchors()) {
                    String[] parts = anchor.split(",");
                    if (parts.length == 2) {
                        int row = Integer.parseInt(parts[0]);
                        int col = Integer.parseInt(parts[1]);
                        int slotIdx = row * cols + col;
                        encoderAnchorsBySlot.put(slotIdx, anchor);
                    }
                }
                for (String anchor : matrixWorkspaceView.getSound2LightAnchors()) {
                    String[] parts = anchor.split(",");
                    if (parts.length == 2) {
                        int row = Integer.parseInt(parts[0]);
                        int col = Integer.parseInt(parts[1]);
                        int slotIdx = row * cols + col;
                        sound2LightAnchorsBySlot.put(slotIdx, anchor);
                    }
                }
            }

            MidiInputService midiInputService = matrixWorkspaceView != null ? matrixWorkspaceView.getMidiInputService() : null;
            java.util.Set<Integer> savedIndices = new java.util.HashSet<>();
            for (MatrixButtonDefinition btn : matrixService.getGrid().getButtons().values()) {
                String controlType = "BUTTON";
                int row = btn.row();
                int col = btn.col();
                if (faderAnchorsBySlot.containsKey(btn.index())) {
                    controlType = "FADER";
                    String[] parts = faderAnchorsBySlot.get(btn.index()).split(",");
                    row = Integer.parseInt(parts[0]);
                    col = Integer.parseInt(parts[1]);
                } else if (encoderAnchorsBySlot.containsKey(btn.index())) {
                    controlType = "ENCODER";
                }

                MidiInputService.MidiBinding binding = midiInputService != null
                        ? midiInputService.getBindingForButton(btn.index()).orElse(null)
                        : null;
                boolean inverted = midiInputService != null && midiInputService.isButtonInverted(btn.index());
                boolean motorFader = midiInputService != null && midiInputService.isMotorFaderEnabled(btn.index());

                if (btn.isAssigned() || !"BUTTON".equals(controlType) || binding != null) {
                    matrixButtonDtos.add(new MatrixButtonDataDto(
                            btn.index(),
                            row,
                            col,
                            btn.name(),
                            btn.color(),
                            btn.targetType().name(),
                            btn.targetId(),
                            btn.triggerMode().name(),
                            controlType,
                            binding != null ? binding.isControlChange() : null,
                            binding != null ? binding.channel() : null,
                            binding != null ? binding.data1() : null,
                            binding != null ? inverted : null,
                            motorFader ? Boolean.TRUE : null
                    ));
                    savedIndices.add(btn.index());
                }
            }

            for (var entry : faderAnchorsBySlot.entrySet()) {
                if (!savedIndices.contains(entry.getKey())) {
                    String[] parts = entry.getValue().split(",");
                    MidiInputService.MidiBinding binding = midiInputService != null
                            ? midiInputService.getBindingForButton(entry.getKey()).orElse(null)
                            : null;
                    boolean inverted = midiInputService != null && midiInputService.isButtonInverted(entry.getKey());
                    boolean motorFader = midiInputService != null && midiInputService.isMotorFaderEnabled(entry.getKey());
                    matrixButtonDtos.add(new MatrixButtonDataDto(
                            entry.getKey(),
                            Integer.parseInt(parts[0]),
                            Integer.parseInt(parts[1]),
                            "",
                            MatrixButtonDefinition.DEFAULT_COLOR,
                            MatrixTargetType.NONE.name(),
                            null,
                            MatrixTriggerMode.TOGGLE.name(),
                            "FADER",
                            binding != null ? binding.isControlChange() : null,
                            binding != null ? binding.channel() : null,
                            binding != null ? binding.data1() : null,
                            binding != null ? inverted : null,
                            motorFader ? Boolean.TRUE : null
                    ));
                }
            }
            for (var entry : encoderAnchorsBySlot.entrySet()) {
                if (!savedIndices.contains(entry.getKey())) {
                    String[] parts = entry.getValue().split(",");
                    matrixButtonDtos.add(new MatrixButtonDataDto(
                            entry.getKey(),
                            Integer.parseInt(parts[0]),
                            Integer.parseInt(parts[1]),
                            "",
                            MatrixButtonDefinition.DEFAULT_COLOR,
                            MatrixTargetType.NONE.name(),
                            null,
                            MatrixTriggerMode.TOGGLE.name(),
                            "ENCODER"
                    ));
                }
            }
            for (var entry : sound2LightAnchorsBySlot.entrySet()) {
                if (!savedIndices.contains(entry.getKey())) {
                    String[] parts = entry.getValue().split(",");
                    matrixButtonDtos.add(new MatrixButtonDataDto(
                            entry.getKey(),
                            Integer.parseInt(parts[0]),
                            Integer.parseInt(parts[1]),
                            "Sound2Light",
                            MatrixButtonDefinition.DEFAULT_COLOR,
                            MatrixTargetType.NONE.name(),
                            null,
                            MatrixTriggerMode.TOGGLE.name(),
                            "SOUND2LIGHT"
                    ));
                }
            }
        }

        String name = currentProjectFile != null ? currentProjectFile.getName().replace(".jdmx", "") : "Default Project";
        SettingsDataDto settingsDto = settingsService.toDto(shortcutService);
        TimelineDataDto timelineDto = showTimelineWorkspaceView != null
                ? showTimelineWorkspaceView.getTimelineService().toProjectDto()
                : TimelineDataDto.empty();
        Sound2LightDataDto sound2LightDto = null;
        if (matrixWorkspaceView != null) {
            var s2l = matrixWorkspaceView.getSound2LightService();
            var locks = s2l.getLocks();
            var th = s2l.getEnergyThresholds();
            sound2LightDto = new Sound2LightDataDto(
                    s2l.getSelectedAudioSource(),
                    locks.isColorLocked(),
                    locks.isMovementLocked(),
                    locks.isStrobeDisabled(),
                    s2l.getInputGain(),
                    th.quietMax(),
                    th.kickMinPeak(),
                    th.kickToMidRatio(),
                    th.peakMinEnergy(),
                    th.peakRelativeRatio()
            );
        }

        return new ProjectData(
                ProjectData.CURRENT_VERSION,
                name,
                java.time.Instant.now().toString(),
                universes,
                fixtures,
                groupDtos,
                sceneDtos,
                chaserDtos,
                settingsDto,
                matrixButtonDtos,
                timelineDto,
                tempoService.getMasterBpm(),
                sound2LightDto
        );
    }

    /** Flag zum Unterdrücken von AutoSave während des Ladens eines Projekts. */
    private volatile boolean applyingProjectData = false;

    /**
     * Wendet geladene Projektdaten auf die DMX-Universen, die Bühne und den Explorer an.
     *
     * @param data Zu aktivierende Projektdaten
     */
    public void applyProjectData(ProjectData data) {
        if (data == null) {
            return;
        }
        applyingProjectData = true;
        try {

        if (data.masterBpm() != null) {
            tempoService.setMasterBpm(data.masterBpm());
        }

        // 1. Universen wiederherstellen
        if (data.universes() != null) {
            for (UniverseDataDto uDto : data.universes()) {
                UniverseConfig cfg = UniverseConfig.defaultFor(uDto.universeIndex())
                        .withInputSource(uDto.inputSource() != null ? uDto.inputSource() : "Kein Input")
                        .withOutputTarget(uDto.outputTarget() != null ? uDto.outputTarget() : "Kein Output")
                        .withArtNetIp(uDto.artNetIp() != null ? uDto.artNetIp() : "127.0.0.1")
                        .withArtNetUniverse(uDto.artNetUniverse())
                        .withArtNetSubnet(uDto.artNetSubnet());
                dmxService.setUniverseConfig(uDto.universeIndex(), cfg);

                if (ioWorkspaceView != null) {
                    List<UniversePatchTable.UniverseRow> rows = ioWorkspaceView.getPatchTable().getUniverseRows();
                    if (uDto.universeIndex() >= 0 && uDto.universeIndex() < rows.size()) {
                        UniversePatchTable.UniverseRow row = rows.get(uDto.universeIndex());
                        row.setConfig(cfg);
                        row.getInputDropdown().selectItem(cfg.inputSource());
                        row.getOutputDropdown().selectItem(cfg.outputTarget());
                    }
                }
            }
        }

        // 2. Fixtures wiederherstellen
        if (stageWorkspaceView != null && data.fixtures() != null) {
            StageCanvasView canvas = stageWorkspaceView.getStageCanvasView();
            ProjectExplorerService explorer = stageWorkspaceView.getExplorerService();
            canvas.clearFixtures();
            explorer.clearItems();

            for (FixtureDataDto fDto : data.fixtures()) {
                FixtureDefinition def = resolveFixtureDefinition(fDto);
                DmxMode mode = null;
                if (def != null && def.getModes() != null && !def.getModes().isEmpty()) {
                    mode = def.getModes().stream()
                            .filter(m -> m.getName().equalsIgnoreCase(fDto.modeName()))
                            .findFirst()
                            .orElse(def.getModes().get(0));
                }

                int targetUniverse = Math.max(1, fDto.universe());
                int targetAddress = Math.max(1, Math.min(512, fDto.startAddress() > 0 ? fDto.startAddress() : 1));

                FixtureInstance instance = new FixtureInstance(
                        fDto.id(),
                        fDto.name(),
                        def,
                        mode,
                        targetUniverse,
                        targetAddress,
                        fDto.stageX(),
                        fDto.stageY()
                );

                String iconName = (def != null && def.getModel() != null && def.getModel().toLowerCase().contains("dimmer"))
                        ? "sun" : "lamp";
                ExplorerItem item = new ExplorerItem(fDto.id(), fDto.name(), ExplorerItemType.FIXTURE, false, iconName, Color.web("#60A5FA"), instance);
                explorer.addItemToFolder(ProjectExplorerService.FOLDER_DEVICES_ID, item);
                canvas.placeFixture(item, fDto.stageX(), fDto.stageY());
            }
            stageWorkspaceView.syncAllFixturesFromDmx();
        }

        // 3. Gerätegruppen wiederherstellen
        if (data.groups() != null && stageWorkspaceView != null) {
            ProjectExplorerService explorer = stageWorkspaceView.getExplorerService();
            for (GroupDataDto gDto : data.groups()) {
                ExplorerItem group = new ExplorerItem(
                        gDto.id(),
                        gDto.name(),
                        ExplorerItemType.GROUP,
                        false,
                        "layers",
                        Color.web("#34D399")
                );
                if (gDto.fixtureIds() != null) {
                    group.setMemberFixtureIds(gDto.fixtureIds());
                }
                group.setSound2LightEnabled(gDto.isSound2LightEnabledEffective());
                group.setSound2LightProfile(gDto.toGroupProfile());
                explorer.addItemToFolder(ProjectExplorerService.FOLDER_GROUPS_ID, group);
            }
        }

        // 4. Szenen wiederherstellen
        if (data.scenes() != null && stageWorkspaceView != null && stageWorkspaceView.getSceneService() != null) {
            ProjectExplorerService explorer = stageWorkspaceView.getExplorerService();
            for (SceneDataDto sDto : data.scenes()) {
                SceneDefinition sceneDef = new SceneDefinition(
                        sDto.id(),
                        sDto.name(),
                        (int) sDto.fadeTimeMs(),
                        sDto.channelValues()
                );
                stageWorkspaceView.getSceneService().registerScene(sceneDef);
                ExplorerItem item = new ExplorerItem(
                        sDto.id(),
                        sDto.name(),
                        ExplorerItemType.CUELIST,
                        false,
                        "bookmark",
                        StudioTheme.COLOR_PRIMARY_ORANGE
                );
                explorer.addItemToFolder(ProjectExplorerService.FOLDER_CUELISTS_ID, item);
            }
        }

        // 5. Chaser wiederherstellen
        if (data.chasers() != null && stageWorkspaceView != null && stageWorkspaceView.getChaserService() != null) {
            ProjectExplorerService explorer = stageWorkspaceView.getExplorerService();
            for (ChaserDataDto cDto : data.chasers()) {
                ChaserDirection dir = ChaserDirection.FORWARD;
                if (cDto.direction() != null) {
                    try {
                        dir = ChaserDirection.valueOf(cDto.direction());
                    } catch (IllegalArgumentException ignored) {
                    }
                }
                ChaserDefinition chaserDef = new ChaserDefinition(cDto.id(), cDto.name(), cDto.bpm(), dir);
                if (cDto.steps() != null) {
                    for (ChaserStepDto stepDto : cDto.steps()) {
                        chaserDef.addStep(new ChaserStep(stepDto.stepId(), stepDto.sceneId(), (int) stepDto.holdTimeMs(), (int) stepDto.fadeTimeMs()));
                    }
                }
                stageWorkspaceView.getChaserService().registerChaser(chaserDef);
                ExplorerItem item = new ExplorerItem(
                        cDto.id(),
                        cDto.name(),
                        ExplorerItemType.CUELIST,
                        false,
                        "list-music",
                        Color.web("#A78BFA")
                );
                explorer.addItemToFolder(ProjectExplorerService.FOLDER_CUELISTS_ID, item);
            }
        }

        // 6. Button Matrix wiederherstellen
        if (matrixService != null) {
            matrixService.clearAllButtons();
            MidiInputService midiInputService = matrixWorkspaceView != null ? matrixWorkspaceView.getMidiInputService() : null;
            if (midiInputService != null) {
                midiInputService.clearAllBindings();
            }
            List<String> restoredFaders = new ArrayList<>();
            List<String> restoredEncoders = new ArrayList<>();
            List<String> restoredSound2Lights = new ArrayList<>();
            if (data.matrixButtons() != null) {
                for (MatrixButtonDataDto bDto : data.matrixButtons()) {
                    String controlType = bDto.effectiveControlType();
                    if ("FADER".equals(controlType)) {
                        restoredFaders.add(bDto.row() + "," + bDto.col());
                    } else if ("ENCODER".equals(controlType)) {
                        restoredEncoders.add(bDto.row() + "," + bDto.col());
                    } else if ("SOUND2LIGHT".equals(controlType)) {
                        restoredSound2Lights.add(bDto.row() + "," + bDto.col());
                    }

                    if (midiInputService != null && bDto.hasMidiBinding()) {
                        MidiInputService.MidiBinding binding = new MidiInputService.MidiBinding(
                                bDto.midiIsControlChange(),
                                bDto.midiChannel(),
                                bDto.midiData1()
                        );
                        midiInputService.restoreBinding(bDto.index(), binding, Boolean.TRUE.equals(bDto.midiInverted()));
                    }
                    if (midiInputService != null && Boolean.TRUE.equals(bDto.midiMotorFader())) {
                        midiInputService.setMotorFaderEnabled(bDto.index(), true);
                    }

                    MatrixTargetType targetType = MatrixTargetType.NONE;
                    try {
                        targetType = MatrixTargetType.valueOf(bDto.targetType());
                    } catch (Exception ignored) {
                    }
                    MatrixTriggerMode triggerMode = MatrixTriggerMode.TOGGLE;
                    try {
                        triggerMode = MatrixTriggerMode.valueOf(bDto.triggerMode());
                    } catch (Exception ignored) {
                    }

                    if (targetType != MatrixTargetType.NONE && bDto.index() >= 0 && bDto.index() < matrixService.getGrid().getTotalButtons()) {
                        MatrixButtonDefinition btn = new MatrixButtonDefinition(
                                bDto.index(),
                                bDto.row(),
                                bDto.col(),
                                bDto.name() != null ? bDto.name() : "",
                                bDto.color() != null ? bDto.color() : MatrixButtonDefinition.DEFAULT_COLOR,
                                targetType,
                                bDto.targetId(),
                                triggerMode
                        );
                        matrixService.getGrid().setButton(btn);
                    }
                }
            }
            if (matrixWorkspaceView != null) {
                matrixWorkspaceView.restoreControls(restoredFaders, restoredEncoders, restoredSound2Lights);
            }
        }

        // 6c. Sound2Light-Engine-Einstellungen wiederherstellen (Audioquelle + Locks)
        if (matrixWorkspaceView != null && data.sound2Light() != null) {
            var s2l = matrixWorkspaceView.getSound2LightService();
            s2l.setSelectedAudioSource(data.sound2Light().audioSource());
            s2l.getLocks().setColorLocked(data.sound2Light().colorLocked());
            s2l.getLocks().setMovementLocked(data.sound2Light().movementLocked());
            s2l.getLocks().setStrobeDisabled(data.sound2Light().strobeDisabled());
            s2l.setInputGain(data.sound2Light().getInputGainEffective());
            s2l.setEnergyThresholds(data.sound2Light().getEnergyThresholdsEffective());
        }

        // 6b. Show-Timeline wiederherstellen (nach Szenen, damit Szenen-Clips verknüpft sind)
        if (showTimelineWorkspaceView != null) {
            showTimelineWorkspaceView.getTimelineService().restoreFromProject(data.timeline());
        }

        // 7. Profileinstellungen wiederherstellen
        if (data.settings() != null) {
            settingsService.applyDto(data.settings(), shortcutService);
            applyUiScale(settingsService.getUiScale());
            if (supportService != null) {
                supportService.setBotConfig(settingsService.getDiscordBotToken(), settingsService.getDiscordRecipientUserId());
            }
        }
        } finally {
            applyingProjectData = false;
        }
    }

    private FixtureDefinition resolveFixtureDefinition(FixtureDataDto dto) {
        if (dto == null) {
            return null;
        }

        // 1. Suche nach exakter ID
        if (dto.definitionId() != null && !dto.definitionId().isBlank()) {
            Optional<FixtureDefinition> byId = fixtureLibraryService.getDefinitionById(dto.definitionId());
            if (byId.isPresent()) {
                return byId.get();
            }
        }

        // 2. Suche nach Modell & Hersteller
        if (dto.model() != null && !dto.model().isBlank()) {
            for (FixtureDefinition def : fixtureLibraryService.getAllDefinitions()) {
                if (def.getModel().equalsIgnoreCase(dto.model().trim())) {
                    if (dto.manufacturer() == null || dto.manufacturer().isBlank()
                            || def.getManufacturer().equalsIgnoreCase(dto.manufacturer().trim())) {
                        return def;
                    }
                }
            }
        }

        // 3. Fallback auf Suchergebnis oder erstes verfügbares Profil
        List<FixtureDefinition> matches = fixtureLibraryService.search(dto.model() != null && !dto.model().isBlank() ? dto.model() : dto.name());
        if (!matches.isEmpty()) {
            return matches.get(0);
        }

        FixtureDefinition fallback = fixtureLibraryService.getAllDefinitions().stream().findFirst().orElse(null);
        log.warn("Fixture-Profil nicht gefunden für '{}' ({} / {}). Fallback auf: {}", dto.name(), dto.manufacturer(), dto.model(), fallback != null ? fallback.getModel() : "null");
        return fallback;
    }

    /**
     * Abwärtskompatible Methode für vorhandene Aufrufe.
     */
    public void showFullscreenHud() {
        showFullscreenHint();
    }

    /**
     * Verarbeitet globale Tastatureingaben unter Berücksichtigung aktiver Overlays.
     */
    private void handleGlobalKeyEvent(KeyEvent event) {
        // 1. Wenn ein Modal-Overlay offen ist: Escape schließt das Overlay
        if (isOverlayShowing()) {
            if (event.getCode() == KeyCode.ESCAPE) {
                hideOverlay();
                event.consume();
            }
            return;
        }

        // 2. Escape verlässt den Vollbildmodus (wenn kein Overlay geöffnet ist)
        if (event.getCode() == KeyCode.ESCAPE) {
            if (getScene() != null && getScene().getWindow() instanceof javafx.stage.Stage stage && stage.isFullScreen()) {
                stage.setFullScreen(false);
                event.consume();
                return;
            }
        }

        // 3. F11 / Konfigurierter Shortcut für Vollbild umschalten
        if (shortcutService.matches(ShortcutAction.FULLSCREEN, event)) {
            toggleFullscreen();
            event.consume();
            return;
        }

        // 4. Tab-Wechsel (1-5 bzw. Numpad 1-5)
        if (shortcutService.matches(ShortcutAction.TAB_STAGE, event)) {
            switchToTab(0);
            event.consume();
            return;
        }
        if (shortcutService.matches(ShortcutAction.TAB_DESK, event)) {
            switchToTab(1);
            event.consume();
            return;
        }
        if (shortcutService.matches(ShortcutAction.TAB_MATRIX, event)) {
            switchToTab(2);
            event.consume();
            return;
        }
        if (shortcutService.matches(ShortcutAction.TAB_TIMELINE, event)) {
            switchToTab(3);
            event.consume();
            return;
        }
        if (shortcutService.matches(ShortcutAction.TAB_IO, event)) {
            switchToTab(4);
            event.consume();
            return;
        }

        // 4b. Leertaste (Spacebar) für die Show-Timeline (Tab 3 = Show-Timeline)
        if (headerBar.getActiveTabIndex() == 3 && event.getCode() == KeyCode.SPACE) {
            Node focusOwner = getScene() != null ? getScene().getFocusOwner() : null;
            if (!(focusOwner instanceof javafx.scene.control.TextInputControl)) {
                TimelineService tService = showTimelineWorkspaceView != null ? showTimelineWorkspaceView.getTimelineService() : null;
                if (tService != null) {
                    if (tService.isPlaying()) {
                        tService.pausePlayback();
                    } else {
                        tService.startPlayback();
                    }
                    event.consume();
                    return;
                }
            }
        }

        // 5. Menü-Aktionen (Strg+N, Strg+O, Strg+S, Strg+Umschalt+S, Strg+Z, Strg+Y)
        if (shortcutService.matches(ShortcutAction.NEW_PROJECT, event)) {
            headerBar.getActionMenu().triggerAction("new_project");
            event.consume();
            return;
        }
        if (shortcutService.matches(ShortcutAction.OPEN_PROJECT, event)) {
            headerBar.getActionMenu().triggerAction("open_file");
            event.consume();
            return;
        }
        if (shortcutService.matches(ShortcutAction.SAVE_PROJECT, event)) {
            headerBar.getActionMenu().triggerAction("save");
            event.consume();
            return;
        }
        if (shortcutService.matches(ShortcutAction.SAVE_AS_PROJECT, event)) {
            headerBar.getActionMenu().triggerAction("save_as");
            event.consume();
            return;
        }
        if (shortcutService.matches(ShortcutAction.UNDO, event)) {
            undo();
            event.consume();
            return;
        }
        if (shortcutService.matches(ShortcutAction.REDO, event)) {
            redo();
            event.consume();
            return;
        }
    }

    /**
     * Zeichnet den aktuellen Projektzustand auf dem Undo-Stack auf.
     */
    public void recordUndoSnapshot() {
        if (undoRedoService != null) {
            undoRedoService.pushUndoState(buildCurrentProjectData());
        }
    }

    /**
     * Macht den letzten Bearbeitungsschritt rückgängig.
     */
    public void undo() {
        if (!undoRedoService.canUndo()) {
            return;
        }
        ProjectData current = buildCurrentProjectData();
        ProjectData prev = undoRedoService.undo(current);
        if (prev != null) {
            applyProjectData(prev);
            if (currentProjectFile != null) {
                saveProjectSilently(currentProjectFile);
            }
            showHudNotification("Rückgängig ausgeführt");
        }
    }

    /**
     * Stellt den zuletzt rückgängig gemachten Bearbeitungsschritt wieder her.
     */
    public void redo() {
        if (!undoRedoService.canRedo()) {
            return;
        }
        ProjectData current = buildCurrentProjectData();
        ProjectData next = undoRedoService.redo(current);
        if (next != null) {
            applyProjectData(next);
            if (currentProjectFile != null) {
                saveProjectSilently(currentProjectFile);
            }
            showHudNotification("Wiederholen ausgeführt");
        }
    }

    /**
     * Liefert den zentralen UndoRedoService des Hauptfensters.
     */
    public UndoRedoService getUndoRedoService() {
        return undoRedoService;
    }

    /**
     * Liefert den zentralen ShortcutService des Hauptfensters.
     */
    public ShortcutService getShortcutService() {
        return shortcutService;
    }

    /**
     * Liefert den zentralen SettingsService des Hauptfensters.
     */
    public SettingsService getSettingsService() {
        return settingsService;
    }

    /**
     * Liefert den zentralen SupportService des Hauptfensters.
     */
    public SupportService getSupportService() {
        return supportService;
    }

    @Override
    protected void layoutChildren() {
        double w = getWidth();
        double h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        double scale = scaleTransform.getX();
        if (scale <= 0.1) {
            scale = 1.0;
        }

        double logicalW = w / scale;
        double logicalH = h / scale;

        scalableRoot.resizeRelocate(0, 0, logicalW, logicalH);
    }

    /**
     * Wendet einen neuen Skalierungsfaktor sofort auf das Hauptfenster an.
     *
     * @param scale Der neue UI-Skalierungsfaktor (z. B. 0.8 für 80%)
     */
    public void applyUiScale(double scale) {
        double s = Math.max(0.5, Math.min(2.5, scale));
        if (settingsService != null && Double.compare(settingsService.getUiScale(), s) != 0) {
            settingsService.setUiScale(s);
        }
        double fxOutputScale = 1.0;
        try {
            fxOutputScale = javafx.stage.Screen.getPrimary().getOutputScaleX();
        } catch (Throwable ignored) {
            // Headless / Test-Fallback
        }
        double effectiveScale = DisplayScaleDetector.computeEffectiveUiScale(
                s, DisplayScaleDetector.detectOsScale(), fxOutputScale);
        scaleTransform.setX(effectiveScale);
        scaleTransform.setY(effectiveScale);
        requestLayout();
    }

    /**
     * Liefert den skalierbaren Root-Container für den Virtual Viewport.
     */
    public StackPane getScalableRoot() {
        return scalableRoot;
    }

    /**
     * Gibt den zentralen {@link MatrixService} zurück.
     *
     * @return der MatrixService
     */
    public MatrixService getMatrixService() {
        return matrixService;
    }

    /**
     * Gibt den Button-Matrix-Workspace (Tab 3) zurück.
     *
     * @return der {@link MatrixWorkspaceView}
     */
    public MatrixWorkspaceView getMatrixWorkspaceView() {
        return matrixWorkspaceView;
    }
}
