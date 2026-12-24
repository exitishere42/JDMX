package de.exit.jdmx.ui.matrix;

import de.exit.jdmx.core.i18n.I18n;
import de.exit.jdmx.core.log.AppLogger;
import de.exit.jdmx.core.model.ExplorerItem;
import de.exit.jdmx.core.model.ExplorerItemType;
import de.exit.jdmx.core.model.MatrixButtonDefinition;
import de.exit.jdmx.core.model.MatrixGridDefinition;
import de.exit.jdmx.core.model.MatrixTargetType;
import de.exit.jdmx.core.model.MatrixTriggerMode;
import de.exit.jdmx.service.ChaserService;
import de.exit.jdmx.service.MatrixService;
import de.exit.jdmx.service.MidiInputService;
import de.exit.jdmx.service.ProjectExplorerService;
import de.exit.jdmx.service.SceneService;
import de.exit.jdmx.ui.component.HardwareEncoder;
import de.exit.jdmx.ui.icon.LucideIcon;
import de.exit.jdmx.ui.stage.ProjectExplorerView;
import de.exit.jdmx.ui.theme.StudioTheme;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Der primäre Arbeitsbereich von Tab 3 (Button Matrix).
 * <p>
 * Folgt exakt dem ergonomischen Zwei-Spalten-Layout der Stage View ({@code StageWorkspaceView}):
 * <ul>
 *     <li><b>Links:</b> Vollflächiger, sauberer Hauptarbeitsbereich ({@link StackPane})</li>
 *     <li><b>Rechts (Volle Höhe):</b> Durchgehender {@link ProjectExplorerView} mit Einklapp- und Ausklapp-Funktion</li>
 * </ul>
 * </p>
 */
public class MatrixWorkspaceView extends SplitPane {

    /** Standard-Teilung des horizontalen Haupt-Splitters (78% Hauptbereich, 22% Explorer). */
    public static final double DEFAULT_HORIZONTAL_RATIO = 0.78;

    /** Kantenlänge der quadratischen Matrix-Slots in Pixeln. */
    public static final double BUTTON_SIZE = 96.0;

    /** Abstand zwischen den Slots im Raster in Pixeln. */
    public static final double GRID_GAP = 10.0;

    /** Außenabstand des Rasters in Pixeln. */
    public static final double GRID_PADDING = 16.0;

    private final MatrixService matrixService;
    private final MidiInputService midiInputService;
    private final ProjectExplorerService explorerService;

    private final StackPane mainArea;
    private final GridPane slotGrid;
    private final List<Region> slotNodes = new ArrayList<>();
    private final List<Button> assignedButtons = new ArrayList<>();
    private final List<VBox> faderNodes = new ArrayList<>();
    private static final javafx.scene.input.DataFormat MOVE_CONTROL_FORMAT =
            new javafx.scene.input.DataFormat("application/x-jdmx-matrix-move");
    private final Set<String> faderAnchors = new HashSet<>();
    private final Map<String, String> faderLabels = new HashMap<>();
    private final List<VBox> encoderNodes = new ArrayList<>();
    private final Set<String> encoderAnchors = new HashSet<>();
    private final Set<String> sound2LightAnchors = new HashSet<>();
    private final de.exit.jdmx.service.Sound2LightService sound2LightService = new de.exit.jdmx.service.Sound2LightService();
    private java.util.function.Consumer<javafx.scene.Node> onShowOverlay;
    private Runnable onHideOverlay;
    private final Map<String, String> encoderLabels = new HashMap<>();
    private final Map<Integer, MatrixFaderCanvas> faderControls = new HashMap<>();
    private final Map<Integer, HardwareEncoder> encoderControls = new HashMap<>();
    private final ProjectExplorerView projectExplorerView;
    private final Button btnExpandProjectExplorer;

    private int currentCols = -1;
    private int currentRows = -1;

    private double lastExpandedRatio = DEFAULT_HORIZONTAL_RATIO;
    private boolean isCollapsed = false;

    /**
     * Erstellt einen neuen {@link MatrixWorkspaceView}.
     *
     * @param matrixService   der MatrixService (darf nicht {@code null} sein)
     * @param explorerService der ProjectExplorerService (darf nicht {@code null} sein)
     */
    public MatrixWorkspaceView(MatrixService matrixService, ProjectExplorerService explorerService) {
        this(matrixService, explorerService, null, null);
    }

    /**
     * Vollständiger Konstruktor für den {@link MatrixWorkspaceView}.
     *
     * @param matrixService   der {@link MatrixService} (darf nicht {@code null} sein)
     * @param explorerService der {@link ProjectExplorerService} (darf nicht {@code null} sein)
     * @param sceneService    der optionale {@link SceneService}
     * @param chaserService   der optionale {@link ChaserService}
     */
    public MatrixWorkspaceView(MatrixService matrixService, ProjectExplorerService explorerService,
                               SceneService sceneService, ChaserService chaserService) {
        this.matrixService = Objects.requireNonNull(matrixService, "matrixService darf nicht null sein");
        this.midiInputService = new MidiInputService(matrixService);
        this.midiInputService.startListening();
        this.explorerService = Objects.requireNonNull(explorerService, "explorerService darf nicht null sein");

        setOrientation(Orientation.HORIZONTAL);
        getStyleClass().add("matrix-workspace-view");

        // 1. Linker Hauptbereich: Vollflächiges Outline-Raster auf sauberer Fläche
        this.mainArea = new StackPane();
        mainArea.setMinWidth(0);
        mainArea.setMinHeight(0);
        mainArea.setStyle("-fx-background-color: " + StudioTheme.HEX_BG_BASE + ";");

        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(mainArea.widthProperty());
        clip.heightProperty().bind(mainArea.heightProperty());
        mainArea.setClip(clip);

        this.slotGrid = new GridPane();
        slotGrid.setMinWidth(0);
        slotGrid.setMinHeight(0);
        slotGrid.setHgap(GRID_GAP);
        slotGrid.setVgap(GRID_GAP);
        slotGrid.setPadding(new Insets(GRID_PADDING));
        slotGrid.getStyleClass().add("matrix-slot-grid");
        StackPane.setAlignment(slotGrid, Pos.TOP_LEFT);
        mainArea.getChildren().add(slotGrid);

        mainArea.widthProperty().addListener((obs, oldW, newW) ->
                updateSlotGridForSize(newW.doubleValue(), mainArea.getHeight()));
        mainArea.heightProperty().addListener((obs, oldH, newH) ->
                updateSlotGridForSize(mainArea.getWidth(), newH.doubleValue()));

        // Ausklapp-Button an der rechten Kante des Hauptbereichs vorbereiten
        this.btnExpandProjectExplorer = new Button();
        btnExpandProjectExplorer.getStyleClass().add("project-explorer-expand-btn");
        btnExpandProjectExplorer.setGraphic(new LucideIcon("arrow-left-to-line", 14, Color.web("#9CA3AF")));
        btnExpandProjectExplorer.setTooltip(new Tooltip("Ausklappen"));
        btnExpandProjectExplorer.setVisible(false);
        btnExpandProjectExplorer.setManaged(false);
        btnExpandProjectExplorer.setOnAction(e -> toggleProjectExplorer());

        StackPane.setAlignment(btnExpandProjectExplorer, Pos.TOP_RIGHT);
        StackPane.setMargin(btnExpandProjectExplorer, new Insets(6, 6, 0, 0));
        mainArea.getChildren().add(btnExpandProjectExplorer);

        // 2. Rechter Bereich: Project Explorer über die volle Höhe
        this.projectExplorerView = new ProjectExplorerView(explorerService, sceneService, chaserService);
        projectExplorerView.setOnToggleCollapse(this::toggleProjectExplorer);

        // 3. Horizontales Haupt-SplitPane zusammenbauen
        getItems().addAll(mainArea, projectExplorerView);
        SplitPane.setResizableWithParent(projectExplorerView, false);
        setDividerPositions(DEFAULT_HORIZONTAL_RATIO);

        // Breite überwachen, um beim ersten Rendern / Tab-Wechsel den Divider zuverlässig zu setzen
        widthProperty().addListener((obs, oldW, newW) -> {
            if (newW.doubleValue() > 0 && !isCollapsed) {
                javafx.application.Platform.runLater(() -> {
                    if (!isCollapsed && !getDividers().isEmpty()) {
                        setDividerPositions(lastExpandedRatio);
                    }
                });
            }
        });

        // Aktive Matrix-Buttons (z. B. via MIDI Hold) visuell synchronisieren
        matrixService.addMatrixChangeListener(() ->
                javafx.application.Platform.runLater(this::updateActiveButtonStyles));

        // Eingehende MIDI-CC-Werte (0..255) auf Fader/Encoder übertragen (ohne Motor-Feedback-Loop)
        midiInputService.setOnControlValueChanged((slotIdx, val) ->
                javafx.application.Platform.runLater(() -> {
                    MatrixFaderCanvas fc = faderControls.get(slotIdx);
                    if (fc != null) {
                        fc.getProperties().put("fromMidi", Boolean.TRUE);
                        fc.setValue(val);
                        fc.getProperties().remove("fromMidi");
                    }
                    HardwareEncoder enc = encoderControls.get(slotIdx);
                    if (enc != null) {
                        enc.setValue(val);
                    }
                }));

        // Wenn eine Szene (z. B. durch die Show-Timeline) aktiviert/deaktiviert wird, zugehörige Matrix-Fader/Encoder synchronisieren
        if (sceneService != null) {
            sceneService.addSceneAppliedListener(sceneId ->
                    javafx.application.Platform.runLater(() -> syncControlsForSceneLevel(sceneId, 255)));
            sceneService.addSceneDeactivatedListener(sceneId ->
                    javafx.application.Platform.runLater(() -> syncControlsForSceneLevel(sceneId, 0)));
        }
    }

    /**
     * Setzt alle Matrix-Fader und -Encoder, denen die angegebene Szene zugewiesen ist, auf den gewünschten Wert (0 oder 255).
     *
     * @param sceneId die ID der Szene
     * @param level   der Zielwert (z. B. {@code 255} beim Aktivieren, {@code 0} beim Beenden)
     */
    public void syncControlsForSceneLevel(String sceneId, int level) {
        if (sceneId == null) {
            return;
        }
        int clamped = Math.max(0, Math.min(255, level));
        for (MatrixButtonDefinition def : matrixService.getGrid().getButtons().values()) {
            if (def.targetType() == MatrixTargetType.SCENE && sceneId.equals(def.targetId())) {
                MatrixFaderCanvas fc = faderControls.get(def.index());
                if (fc != null) {
                    fc.getProperties().put("fromTimeline", Boolean.TRUE);
                    fc.setValue(clamped);
                    fc.getProperties().remove("fromTimeline");
                    midiInputService.sendMotorFaderValue(def.index(), clamped);
                }
                HardwareEncoder enc = encoderControls.get(def.index());
                if (enc != null) {
                    enc.setValue(clamped);
                }
            }
        }
    }

    /**
     * Setzt alle Matrix-Fader und -Encoder auf {@code 0} zurück und sendet den Nullwert an verbundene Motorfader.
     */
    public void resetAllFadersAndEncoders() {
        Runnable resetAction = () -> {
            for (Map.Entry<Integer, MatrixFaderCanvas> entry : faderControls.entrySet()) {
                MatrixFaderCanvas fc = entry.getValue();
                if (fc != null) {
                    fc.getProperties().put("fromTimeline", Boolean.TRUE);
                    fc.setValue(0);
                    fc.getProperties().remove("fromTimeline");
                }
                midiInputService.sendMotorFaderValue(entry.getKey(), 0);
            }
            for (Map.Entry<Integer, HardwareEncoder> entry : encoderControls.entrySet()) {
                HardwareEncoder enc = entry.getValue();
                if (enc != null) {
                    enc.setValue(0);
                }
                midiInputService.sendMotorFaderValue(entry.getKey(), 0);
            }
        };
        if (javafx.application.Platform.isFxApplicationThread()) {
            resetAction.run();
        } else {
            javafx.application.Platform.runLater(resetAction);
        }
    }

    /**
     * Schaltet das Ein- und Ausklappen des Project Explorers um (wie in StageWorkspaceView).
     */
    public void toggleProjectExplorer() {
        if (!getDividers().isEmpty()) {
            if (!isCollapsed) {
                double currentPos = getDividers().getFirst().getPosition();
                if (currentPos < 0.98) {
                    lastExpandedRatio = currentPos;
                }
                projectExplorerView.setMinWidth(0);
                projectExplorerView.setMaxWidth(0);
                projectExplorerView.setVisible(false);
                projectExplorerView.setManaged(false);
                setDividerPositions(1.0);
                isCollapsed = true;
                btnExpandProjectExplorer.setVisible(true);
                btnExpandProjectExplorer.setManaged(true);
            } else {
                btnExpandProjectExplorer.setVisible(false);
                btnExpandProjectExplorer.setManaged(false);
                projectExplorerView.setVisible(true);
                projectExplorerView.setManaged(true);
                projectExplorerView.setMinWidth(ProjectExplorerView.DEFAULT_MIN_WIDTH);
                projectExplorerView.setMaxWidth(Double.MAX_VALUE);
                setDividerPositions(lastExpandedRatio > 0 && lastExpandedRatio < 0.98 ? lastExpandedRatio : DEFAULT_HORIZONTAL_RATIO);
                isCollapsed = false;
            }
        } else {
            isCollapsed = !isCollapsed;
            projectExplorerView.setVisible(!isCollapsed);
            projectExplorerView.setManaged(!isCollapsed);
            btnExpandProjectExplorer.setVisible(isCollapsed);
            btnExpandProjectExplorer.setManaged(isCollapsed);
        }
    }

    /**
     * Liefert die aktuelle Position des horizontalen Haupt-Splitters (zwischen Arbeitsbereich und Explorer).
     *
     * @return die Divider-Position (0.0 bis 1.0)
     */
    public double getHorizontalDividerPosition() {
        if (lastExpandedRatio > 0.0) {
            return lastExpandedRatio;
        }
        if (!getDividers().isEmpty()) {
            return getDividers().getFirst().getPosition();
        }
        return lastExpandedRatio;
    }

    /**
     * Setzt die Position des horizontalen Haupt-Splitters synchron (z. B. aus anderen Workspace-Tabs).
     *
     * @param ratio die gewünschte Divider-Position
     */
    public void setHorizontalDividerPosition(double ratio) {
        if (ratio > 0.0 && ratio < 0.98) {
            this.lastExpandedRatio = ratio;
            if (!isCollapsed) {
                setDividerPositions(ratio);
            }
        }
    }

    /**
     * Gibt an, ob der rechte Project Explorer eingeklappt ist.
     *
     * @return {@code true}, wenn eingeklappt
     */
    public boolean isExplorerCollapsed() {
        return isCollapsed;
    }

    /**
     * Berechnet die Anzahl passender Spalten und Zeilen für die angegebene Flächengröße
     * und baut das Outline-Raster bei Änderung neu auf.
     *
     * @param width  verfügbare Breite in Pixeln
     * @param height verfügbare Höhe in Pixeln
     */
    public void updateSlotGridForSize(double width, double height) {
        if (width <= 0 || height <= 0) {
            return;
        }
        int cols = Math.max(0, (int) Math.floor((width - (2 * GRID_PADDING) + GRID_GAP) / (BUTTON_SIZE + GRID_GAP)));
        int rows = Math.max(0, (int) Math.floor((height - (2 * GRID_PADDING) + GRID_GAP) / (BUTTON_SIZE + GRID_GAP)));

        if (cols == currentCols && rows == currentRows) {
            return;
        }

        currentCols = cols;
        currentRows = rows;
        rebuildGridCells();
    }

    /**
     * Baut alle Zellen des Rasters (leere Outline-Slots und zugewiesene Flash-Buttons) neu auf.
     */
    public void rebuildGridCells() {
        if (currentCols <= 0 || currentRows <= 0) {
            return;
        }
        slotGrid.getChildren().clear();
        slotNodes.clear();
        assignedButtons.clear();
        faderNodes.clear();
        encoderNodes.clear();
        faderControls.clear();
        encoderControls.clear();

        for (int row = 0; row < currentRows; row++) {
            for (int col = 0; col < currentCols; col++) {
                String topKey = key(row, col);
                if (faderAnchors.contains(topKey)) {
                    VBox faderCard = createFaderCard(row, col, faderLabels.getOrDefault(topKey, I18n.get("matrix.fader.default_name")));
                    faderNodes.add(faderCard);
                    slotGrid.add(faderCard, col, row, 1, 2);
                    continue;
                }
                if (row > 0 && faderAnchors.contains(key(row - 1, col))) {
                    // Untere Hälfte eines bereits gerenderten 2-Slot-Faders überspringen
                    continue;
                }
                if (encoderAnchors.contains(topKey)) {
                    VBox encoderCard = createEncoderCard(row, col, encoderLabels.getOrDefault(topKey, I18n.get("matrix.encoder.default_name")));
                    encoderNodes.add(encoderCard);
                    slotGrid.add(encoderCard, col, row);
                    continue;
                }
                if (sound2LightAnchors.contains(topKey)) {
                    StackPane s2lCard = createSound2LightCard(row, col);
                    slotGrid.add(s2lCard, col, row);
                    continue;
                }

                int slotIndex = row * currentCols + col;
                MatrixButtonDefinition def = matrixService.getGrid().getButtons().get(slotIndex);
                if (def != null && def.targetType() != MatrixTargetType.NONE) {
                    Button padBtn = createPadButton(def, row, col);
                    installDropTarget(padBtn, row, col);
                    assignedButtons.add(padBtn);
                    slotGrid.add(padBtn, col, row);
                } else {
                    Region slotOutline = new Region();
                    slotOutline.setPrefSize(BUTTON_SIZE, BUTTON_SIZE);
                    slotOutline.setMinSize(BUTTON_SIZE, BUTTON_SIZE);
                    slotOutline.setMaxSize(BUTTON_SIZE, BUTTON_SIZE);
                    slotOutline.setPickOnBounds(true);
                    slotOutline.getStyleClass().add("matrix-slot-outline");
                    final int targetRow = row;
                    final int targetCol = col;
                    slotOutline.setOnContextMenuRequested(e -> {
                        if (slotOutline.getScene() != null && slotOutline.getScene().getWindow() != null) {
                            MatrixButtonContextMenu menu = new MatrixButtonContextMenu();
                            menu.setMode(MatrixButtonContextMenu.Mode.EMPTY_SLOT);
                            menu.setFaderCreateEnabled(canCreateFaderAt(targetRow, targetCol));
                            menu.setOnCreateFaderRequested(() ->
                                    createFaderAtSlot(targetRow, targetCol, I18n.get("matrix.fader.default_name")));
                            menu.setOnCreateEncoderRequested(() ->
                                    createEncoderAtSlot(targetRow, targetCol, I18n.get("matrix.encoder.default_name")));
                            menu.setOnAddSound2LightRequested(() -> createSound2LightAtSlot(targetRow, targetCol));
                            menu.setSound2LightCreateEnabled(sound2LightAnchors.isEmpty());
                            menu.showMenu(slotOutline.getScene().getWindow(), e.getScreenX(), e.getScreenY());
                        }
                        e.consume();
                    });
                    installDropTarget(slotOutline, row, col);
                    slotNodes.add(slotOutline);
                    slotGrid.add(slotOutline, col, row);
                }
            }
        }
    }

    private Button createPadButton(MatrixButtonDefinition def, int row, int col) {
        Button padButton = new Button(def.name());
        padButton.setPrefSize(BUTTON_SIZE, BUTTON_SIZE);
        padButton.setMinSize(BUTTON_SIZE, BUTTON_SIZE);
        padButton.setMaxSize(BUTTON_SIZE, BUTTON_SIZE);
        padButton.setWrapText(true);
        padButton.setUserData(def.index());
        padButton.getStyleClass().add("matrix-pad-btn");

        padButton.setOnMousePressed(e -> {
            if (e.isControlDown()) {
                return;
            }
            if (e.isPrimaryButtonDown()) {
                pressSlotButton(def.index());
            }
        });
        padButton.setOnMouseReleased(e -> {
            if (e.isControlDown()) {
                return;
            }
            MatrixButtonDefinition current = matrixService.getGrid().getButton(def.index());
            if (current == null || current.triggerMode() != de.exit.jdmx.core.model.MatrixTriggerMode.TOGGLE) {
                releaseSlotButton(def.index());
            }
        });

        padButton.setOnContextMenuRequested(e -> {
            if (padButton.getScene() != null && padButton.getScene().getWindow() != null) {
                MatrixButtonDefinition current = matrixService.getGrid().getButton(def.index());
                MatrixButtonContextMenu menu = new MatrixButtonContextMenu();
                menu.setMode(MatrixButtonContextMenu.Mode.BUTTON);
                menu.setToggleModeEnabled(current != null && current.triggerMode() == de.exit.jdmx.core.model.MatrixTriggerMode.TOGGLE);
                menu.setOnToggleModeToggled(enabled ->
                        matrixService.setTriggerMode(def.index(), enabled
                                ? de.exit.jdmx.core.model.MatrixTriggerMode.TOGGLE
                                : de.exit.jdmx.core.model.MatrixTriggerMode.FLASH));
                menu.setFaderCreateEnabled(canCreateFaderAt(row, col));
                menu.setOnCreateFaderRequested(() -> createFaderAtSlot(row, col, def.name()));
                menu.setOnCreateEncoderRequested(() -> createEncoderAtSlot(row, col, def.name()));
                menu.setOnAddSound2LightRequested(() -> createSound2LightAtSlot(row, col));
                menu.setSound2LightCreateEnabled(sound2LightAnchors.isEmpty());
                menu.setOnMidiLearnRequested(() ->
                        midiInputService.startLearn(def.index(), binding ->
                                javafx.application.Platform.runLater(menu::markMidiLearned)));
                menu.setOnLearnCancelled(midiInputService::cancelLearn);
                menu.setOnDeleteRequested(() -> clearSlotButton(def.index()));
                menu.showMenu(padButton.getScene().getWindow(), e.getScreenX(), e.getScreenY());
            }
            e.consume();
        });

        installCtrlDragSource(padButton, "BUTTON:" + row + "," + col);
        return padButton;
    }

    private VBox createFaderCard(int topRow, int col, String title) {
        double faderHeight = BUTTON_SIZE * 2 + GRID_GAP;
        int slotIndex = (topRow + 1) * Math.max(1, currentCols) + col;

        VBox card = new VBox(2);
        card.setPrefSize(BUTTON_SIZE, faderHeight);
        card.setMinSize(BUTTON_SIZE, faderHeight);
        card.setMaxSize(BUTTON_SIZE, faderHeight);
        card.setAlignment(Pos.CENTER);
        card.getStyleClass().add("matrix-fader-card");

        MatrixFaderCanvas faderCanvas = new MatrixFaderCanvas(BUTTON_SIZE - 12, faderHeight - 28);
        VBox.setVgrow(faderCanvas, Priority.ALWAYS);
        faderControls.put(slotIndex, faderCanvas);
        if (midiInputService != null) {
            midiInputService.setContinuousControlSlot(slotIndex, true);
        }

        Label lblValue = new Label("0");
        lblValue.setStyle("-fx-text-fill: #9CA3AF; -fx-font-size: 11px; -fx-font-weight: bold;");
        faderCanvas.valueProperty().addListener((obs, oldV, newV) -> {
            int val = newV.intValue();
            lblValue.setText(String.valueOf(val));
            if (!Boolean.TRUE.equals(faderCanvas.getProperties().get("fromTimeline"))) {
                matrixService.setSlotLevel(slotIndex, val);
                if (!Boolean.TRUE.equals(faderCanvas.getProperties().get("fromMidi"))) {
                    midiInputService.sendMotorFaderValue(slotIndex, val);
                }
            }
        });

        card.getChildren().addAll(faderCanvas, lblValue);
        installDropTarget(card, topRow + 1, col);

        card.setOnContextMenuRequested(e -> {
            if (card.getScene() != null && card.getScene().getWindow() != null) {
                MatrixButtonContextMenu menu = new MatrixButtonContextMenu();
                menu.setMode(MatrixButtonContextMenu.Mode.FADER);
                menu.setMotorFaderEnabled(midiInputService.isMotorFaderEnabled(slotIndex));
                menu.setOnMotorFaderToggled(enabled -> midiInputService.setMotorFaderEnabled(slotIndex, enabled));
                menu.setMidiInverted(midiInputService.isButtonInverted(slotIndex));
                menu.setOnMidiInvertToggled(() ->
                        menu.setMidiInverted(midiInputService.toggleButtonInverted(slotIndex)));
                menu.setOnMidiLearnRequested(() ->
                        midiInputService.startLearn(slotIndex, binding ->
                                javafx.application.Platform.runLater(menu::markMidiLearned)));
                menu.setOnLearnCancelled(midiInputService::cancelLearn);
                menu.setOnDeleteRequested(() -> clearFaderAtSlot(topRow, col));
                menu.showMenu(card.getScene().getWindow(), e.getScreenX(), e.getScreenY());
            }
            e.consume();
        });

        installCtrlDragSource(card, "FADER:" + topRow + "," + col);
        return card;
    }

    private VBox createEncoderCard(int row, int col, String title) {
        int slotIndex = row * Math.max(1, currentCols) + col;

        VBox card = new VBox(1);
        card.setPrefSize(BUTTON_SIZE, BUTTON_SIZE);
        card.setMinSize(BUTTON_SIZE, BUTTON_SIZE);
        card.setMaxSize(BUTTON_SIZE, BUTTON_SIZE);
        card.setAlignment(Pos.CENTER);
        card.getStyleClass().add("matrix-encoder-card");

        HardwareEncoder hardwareEncoder = new HardwareEncoder();
        hardwareEncoder.setPrefSize(68, 68);
        hardwareEncoder.setMinSize(64, 64);
        hardwareEncoder.setMaxSize(68, 68);
        hardwareEncoder.setAccentColor(Color.web("#38BDF8"));
        encoderControls.put(slotIndex, hardwareEncoder);
        if (midiInputService != null) {
            midiInputService.setContinuousControlSlot(slotIndex, true);
        }

        Label lblValue = new Label("0");
        lblValue.setStyle("-fx-text-fill: #9CA3AF; -fx-font-size: 10px; -fx-font-weight: bold;");
        hardwareEncoder.valueProperty().addListener((obs, oldV, newV) -> {
            int val = newV.intValue();
            lblValue.setText(String.valueOf(val));
            matrixService.setSlotLevel(slotIndex, val);
        });

        card.getChildren().addAll(hardwareEncoder, lblValue);
        installDropTarget(card, row, col);

        card.setOnContextMenuRequested(e -> {
            if (card.getScene() != null && card.getScene().getWindow() != null) {
                MatrixButtonContextMenu menu = new MatrixButtonContextMenu();
                menu.setMode(MatrixButtonContextMenu.Mode.FADER);
                menu.setMidiInverted(midiInputService.isButtonInverted(slotIndex));
                menu.setOnMidiInvertToggled(() ->
                        menu.setMidiInverted(midiInputService.toggleButtonInverted(slotIndex)));
                menu.setOnMidiLearnRequested(() ->
                        midiInputService.startLearn(slotIndex, binding ->
                                javafx.application.Platform.runLater(menu::markMidiLearned)));
                menu.setOnLearnCancelled(midiInputService::cancelLearn);
                menu.setOnDeleteRequested(() -> clearEncoderAtSlot(row, col));
                menu.showMenu(card.getScene().getWindow(), e.getScreenX(), e.getScreenY());
            }
            e.consume();
        });

        installCtrlDragSource(card, "ENCODER:" + row + "," + col);
        return card;
    }

    private static String key(int row, int col) {
        return row + "," + col;
    }

    /**
     * Prüft, ob an der angegebenen Position ein Fader nach oben (über {@code row - 1} und {@code row}) erstellt werden kann.
     *
     * @param row Zeilenindex
     * @param col Spaltenindex
     * @return {@code true}, wenn {@code row > 0} und beide Slots frei sind
     */
    public boolean canCreateFaderAt(int row, int col) {
        if (row <= 0 || col < 0) {
            return false;
        }
        String topKey = key(row - 1, col);
        String bottomKey = key(row, col);
        if (faderAnchors.contains(topKey) || faderAnchors.contains(bottomKey)
                || (row > 1 && faderAnchors.contains(key(row - 2, col)))) {
            return false;
        }
        if (encoderAnchors.contains(topKey) || encoderAnchors.contains(bottomKey)
                || sound2LightAnchors.contains(topKey) || sound2LightAnchors.contains(bottomKey)) {
            return false;
        }
        int cols = Math.max(1, currentCols);
        int topIndex = (row - 1) * cols + col;
        MatrixButtonDefinition topBtn = matrixService.getGrid().getButton(topIndex);
        return topBtn == null || !topBtn.isAssigned();
    }

    /**
     * Erstellt einen 2-Slot-Fader nach oben über {@code (row - 1, col)} und {@code (row, col)}.
     *
     * @param row   untere Zeilenposition
     * @param col   Spaltenposition
     * @param label Beschriftung des Faders
     */
    public void createFaderAtSlot(int row, int col, String label) {
        if (!canCreateFaderAt(row, col)) {
            return;
        }
        int cols = Math.max(1, currentCols);
        int bottomIndex = row * cols + col;
        matrixService.clearButton(bottomIndex);

        int topRow = row - 1;
        String anchorKey = key(topRow, col);
        faderAnchors.add(anchorKey);
        faderLabels.put(anchorKey, (label != null && !label.isBlank()) ? label : I18n.get("matrix.fader.default_name"));
        rebuildGridCells();
    }

    /**
     * Entfernt einen Fader an seiner oberen Anker-Position und stellt beide leeren Slots wieder her.
     *
     * @param topRow obere Zeilenposition des Faders
     * @param col    Spaltenposition
     */
    public void clearFaderAtSlot(int topRow, int col) {
        String anchorKey = key(topRow, col);
        faderAnchors.remove(anchorKey);
        faderLabels.remove(anchorKey);
        if (midiInputService != null) {
            int slotIndex = (topRow + 1) * getCols() + col;
            midiInputService.setContinuousControlSlot(slotIndex, false);
        }
        rebuildGridCells();
    }

    /**
     * Gibt eine unveränderliche Liste aller gerenderten Fader-Karten zurück.
     *
     * @return Liste der {@link VBox}-Fader
     */
    public List<VBox> getFaderNodes() {
        return Collections.unmodifiableList(faderNodes);
    }

    /**
     * Komfortmethode zum Erstellen eines 1×2-Faders mit Standardbeschriftung.
     *
     * @param row untere Zeilenposition
     * @param col Spaltenposition
     */
    public void convertSlotToFader(int row, int col) {
        createFaderAtSlot(row, col, null);
    }

    /**
     * Komfortmethode zum Erstellen eines 1×1-Encoders mit Standardbeschriftung.
     *
     * @param row Zeilenposition
     * @param col Spaltenposition
     */
    public void convertSlotToEncoder(int row, int col) {
        createEncoderAtSlot(row, col, null);
    }

    /**
     * Prüft, ob an der angegebenen oberen Anker-Position ein Fader existiert.
     *
     * @param topRow obere Zeilenposition
     * @param col    Spaltenposition
     * @return {@code true}, wenn ein Fader dort verankert ist
     */
    public boolean hasFaderAt(int topRow, int col) {
        return faderAnchors.contains(key(topRow, col));
    }

    /**
     * Prüft, ob an der angegebenen Position ein Encoder existiert.
     *
     * @param row Zeilenposition
     * @param col Spaltenposition
     * @return {@code true}, wenn ein Encoder dort verankert ist
     */
    public boolean hasEncoderAt(int row, int col) {
        return encoderAnchors.contains(key(row, col));
    }

    /**
     * Erstellt einen 1×1-Sound2Light-Toggle-Button an der angegebenen Position.
     *
     * @param row Zeilenposition
     * @param col Spaltenposition
     */
    public void createSound2LightAtSlot(int row, int col) {
        if (!sound2LightAnchors.isEmpty()) {
            return;
        }
        int slotIndex = row * Math.max(1, currentCols) + col;
        matrixService.clearButton(slotIndex);
        sound2LightAnchors.add(key(row, col));
        rebuildGridCells();
    }

    /**
     * Entfernt einen Sound2Light-Toggle-Button an der angegebenen Position.
     *
     * @param row Zeilenposition
     * @param col Spaltenposition
     */
    public void clearSound2LightAtSlot(int row, int col) {
        sound2LightAnchors.remove(key(row, col));
        rebuildGridCells();
    }

    /**
     * Prüft, ob an der angegebenen Position ein Sound2Light-Toggle-Button existiert.
     *
     * @param row Zeilenposition
     * @param col Spaltenposition
     * @return {@code true}, wenn ein Sound2Light-Button dort verankert ist
     */
    public boolean hasSound2LightAt(int row, int col) {
        return sound2LightAnchors.contains(key(row, col));
    }

    /**
     * Liefert den {@link de.exit.jdmx.service.Sound2LightService} dieser Matrix-Ansicht.
     *
     * @return Sound2Light-Service
     */
    public de.exit.jdmx.service.Sound2LightService getSound2LightService() {
        return sound2LightService;
    }

    /**
     * Verknüpft den {@link de.exit.jdmx.service.Sound2LightService} mit DMX- und Fixture-Service.
     *
     * @param dmxService     der DMX-Service
     * @param fixtureService der Fixture-Service
     */
    public void bindSound2Light(de.exit.jdmx.service.DmxService dmxService, ProjectExplorerService explorerService) {
        sound2LightService.bindDmxAndFixtures(dmxService, explorerService);
    }

    /**
     * Setzt die Handler zum zentrierten Anzeigen und Schließen von In-App-Overlays über das Hauptfenster.
     *
     * @param onShowOverlay Handler zum Anzeigen eines Overlay-Nodes
     * @param onHideOverlay Handler zum Schließen des Overlays
     */
    public void setOverlayHandlers(java.util.function.Consumer<javafx.scene.Node> onShowOverlay, Runnable onHideOverlay) {
        this.onShowOverlay = onShowOverlay;
        this.onHideOverlay = onHideOverlay;
    }

    private StackPane createSound2LightCard(int row, int col) {
        StackPane card = new StackPane();
        card.setPrefSize(BUTTON_SIZE, BUTTON_SIZE);
        card.setMinSize(BUTTON_SIZE, BUTTON_SIZE);
        card.setMaxSize(BUTTON_SIZE, BUTTON_SIZE);
        card.setPadding(new Insets(6));
        card.setCursor(javafx.scene.Cursor.HAND);

        Label bpmLabel = new Label("-- BPM");
        bpmLabel.setStyle("-fx-font-size: 10px; -fx-font-weight: bold; -fx-text-fill: #A1A1AA;");
        StackPane.setAlignment(bpmLabel, javafx.geometry.Pos.TOP_LEFT);

        javafx.scene.shape.Circle beatDot = new javafx.scene.shape.Circle(5);
        beatDot.setFill(Color.web("#3F3F46"));
        StackPane.setAlignment(beatDot, javafx.geometry.Pos.TOP_RIGHT);

        Label titleLabel = new Label("Sound2Light");
        titleLabel.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #E4E4E7;");
        StackPane.setAlignment(titleLabel, javafx.geometry.Pos.CENTER);

        card.getChildren().addAll(bpmLabel, beatDot, titleLabel);

        Runnable refreshStyle = () -> {
            boolean active = sound2LightService.isEnabled();
            if (active) {
                card.setStyle("-fx-background-color: #27272A; -fx-background-radius: 8; -fx-border-color: #EF4444; -fx-border-width: 1.5; -fx-border-radius: 8;");
                double bpm = sound2LightService.getBpm();
                bpmLabel.setText(bpm > 0 ? Math.round(bpm) + " BPM" : "-- BPM");
                bpmLabel.setStyle("-fx-font-size: 10px; -fx-font-weight: bold; -fx-text-fill: #F4F4F5;");
            } else {
                card.setStyle("-fx-background-color: #18181B; -fx-background-radius: 8; -fx-border-color: #3F3F46; -fx-border-width: 1; -fx-border-radius: 8;");
                bpmLabel.setText("-- BPM");
                bpmLabel.setStyle("-fx-font-size: 10px; -fx-font-weight: bold; -fx-text-fill: #A1A1AA;");
                beatDot.setFill(Color.web("#3F3F46"));
            }
        };
        refreshStyle.run();

        javafx.animation.PauseTransition beatFade = new javafx.animation.PauseTransition(javafx.util.Duration.millis(140));
        beatFade.setOnFinished(ev -> beatDot.setFill(Color.web("#3F3F46")));

        sound2LightService.addStateListener((enabled, bpm, beatActive) ->
                javafx.application.Platform.runLater(() -> {
                    refreshStyle.run();
                    if (enabled && beatActive) {
                        beatDot.setFill(Color.web("#EF4444"));
                        beatFade.playFromStart();
                    }
                }));

        card.setOnMouseClicked(e -> {
            if (e.isControlDown()) {
                e.consume();
                return;
            }
            if (e.getButton() == javafx.scene.input.MouseButton.PRIMARY) {
                sound2LightService.toggle();
                refreshStyle.run();
                e.consume();
            } else if (e.getButton() == javafx.scene.input.MouseButton.SECONDARY) {
                if (card.getScene() != null && card.getScene().getWindow() != null) {
                    MatrixButtonContextMenu menu = new MatrixButtonContextMenu();
                    menu.setMode(MatrixButtonContextMenu.Mode.SOUND2LIGHT);
                    menu.setOnSound2LightSettingsRequested(this::showSound2LightOverlay);
                    menu.setOnDeleteRequested(() -> clearSound2LightAtSlot(row, col));
                    menu.showMenu(card.getScene().getWindow(), e.getScreenX(), e.getScreenY());
                }
                e.consume();
            }
        });

        installCtrlDragSource(card, "SOUND2LIGHT:" + row + "," + col);
        return card;
    }

    /**
     * Liefert alle aktuell gesetzten Fader-Anker im Format {@code "topRow:col"}.
     *
     * @return unveränderliche Menge der Fader-Anker
     */
    public Set<String> getFaderAnchors() {
        return Collections.unmodifiableSet(new HashSet<>(faderAnchors));
    }

    /**
     * Liefert alle aktuell gesetzten Encoder-Anker im Format {@code "row:col"}.
     *
     * @return unveränderliche Menge der Encoder-Anker
     */
    public Set<String> getEncoderAnchors() {
        return Collections.unmodifiableSet(new HashSet<>(encoderAnchors));
    }

    /**
     * Liefert alle aktuell gesetzten Sound2Light-Anker im Format {@code "row,col"}.
     *
     * @return unveränderliche Menge der Sound2Light-Anker
     */
    public Set<String> getSound2LightAnchors() {
        return Collections.unmodifiableSet(new HashSet<>(sound2LightAnchors));
    }

    /**
     * Liefert die aktuelle Spaltenanzahl des Matrix-Rasters.
     *
     * @return Spaltenanzahl
     */
    public int getCols() {
        return matrixService.getGrid().getCols();
    }

    /**
     * Entfernt alle Fader- und Encoder-Definitionen aus der Ansicht und baut das Raster neu auf.
     */
    public void clearAllControls() {
        faderAnchors.clear();
        faderLabels.clear();
        faderControls.clear();
        encoderAnchors.clear();
        encoderLabels.clear();
        encoderControls.clear();
        sound2LightAnchors.clear();
        rebuildGridCells();
    }

    /**
     * Stellt Fader- und Encoder-Anker aus einem geladenen Projekt wieder her und baut das Raster neu auf.
     *
     * @param faders   Fader-Anker im Format {@code "topRow,col"}
     * @param encoders Encoder-Anker im Format {@code "row,col"}
     */
    public void restoreControls(java.util.Collection<String> faders, java.util.Collection<String> encoders) {
        restoreControls(faders, encoders, List.of());
    }

    /**
     * Stellt Fader-, Encoder- und Sound2Light-Anker aus einem geladenen Projekt wieder her und baut das Raster neu auf.
     *
     * @param faders       Fader-Anker im Format {@code "topRow,col"}
     * @param encoders     Encoder-Anker im Format {@code "row,col"}
     * @param sound2Lights Sound2Light-Anker im Format {@code "row,col"}
     */
    public void restoreControls(
            java.util.Collection<String> faders,
            java.util.Collection<String> encoders,
            java.util.Collection<String> sound2Lights
    ) {
        faderAnchors.clear();
        faderLabels.clear();
        faderControls.clear();
        encoderAnchors.clear();
        encoderLabels.clear();
        encoderControls.clear();
        sound2LightAnchors.clear();
        if (faders != null) {
            for (String anchor : faders) {
                faderAnchors.add(anchor);
                faderLabels.put(anchor, I18n.get("matrix.fader.default_name"));
            }
        }
        if (encoders != null) {
            for (String anchor : encoders) {
                encoderAnchors.add(anchor);
                encoderLabels.put(anchor, I18n.get("matrix.encoder.default_name"));
            }
        }
        if (sound2Lights != null) {
            sound2LightAnchors.addAll(sound2Lights);
        }
        rebuildGridCells();
    }

    private void showSound2LightOverlay() {
        if (onShowOverlay != null) {
            Sound2LightSettingsOverlay overlay = new Sound2LightSettingsOverlay(sound2LightService, onHideOverlay);
            onShowOverlay.accept(overlay);
        }
    }

    /**
     * Erstellt einen 1×1-Encoder an der angegebenen Position.
     *
     * @param row   Zeilenposition
     * @param col   Spaltenposition
     * @param label Beschriftung des Encoders
     */
    public void createEncoderAtSlot(int row, int col, String label) {
        if (row < 0 || col < 0) {
            return;
        }
        int cols = Math.max(1, currentCols);
        matrixService.clearButton(row * cols + col);

        String anchorKey = key(row, col);
        encoderAnchors.add(anchorKey);
        encoderLabels.put(anchorKey, (label != null && !label.isBlank()) ? label : I18n.get("matrix.encoder.default_name"));
        rebuildGridCells();
    }

    /**
     * Entfernt einen 1×1-Encoder an der angegebenen Position.
     *
     * @param row Zeilenposition
     * @param col Spaltenposition
     */
    public void clearEncoderAtSlot(int row, int col) {
        String anchorKey = key(row, col);
        encoderAnchors.remove(anchorKey);
        encoderLabels.remove(anchorKey);
        rebuildGridCells();
    }

    /**
     * Gibt eine unveränderliche Liste aller gerenderten Encoder-Karten zurück.
     *
     * @return Liste der {@link VBox}-Encoder
     */
    public List<VBox> getEncoderNodes() {
        return Collections.unmodifiableList(encoderNodes);
    }

    private void updateActiveButtonStyles() {
        for (Button btn : assignedButtons) {
            if (btn.getUserData() instanceof Integer idx) {
                boolean active = matrixService.isButtonActive(idx);
                if (active) {
                    if (!btn.getStyleClass().contains("matrix-pad-active")) {
                        btn.getStyleClass().add("matrix-pad-active");
                    }
                } else {
                    btn.getStyleClass().remove("matrix-pad-active");
                }
            }
        }
    }

    /**
     * Gibt den {@link MidiInputService} zurück.
     *
     * @return der {@link MidiInputService}
     */
    public MidiInputService getMidiInputService() {
        return midiInputService;
    }

    private void installCtrlDragSource(Node node, String payload) {
        node.setOnDragDetected(e -> {
            if (!e.isControlDown()) {
                return;
            }
            Dragboard db = node.startDragAndDrop(TransferMode.MOVE);
            javafx.scene.input.ClipboardContent cc = new javafx.scene.input.ClipboardContent();
            cc.put(MOVE_CONTROL_FORMAT, payload);
            db.setContent(cc);
            e.consume();
        });
    }

    private boolean canMoveControlTo(String payload, int targetRow, int targetCol) {
        if (payload == null) {
            return false;
        }
        if (payload.startsWith("FADER:")) {
            return canCreateFaderAt(targetRow, targetCol);
        }
        return true;
    }

    /**
     * Verschiebt ein Matrix-Element (Button, Fader, Encoder oder Sound2Light) samt Ziel und MIDI-Binding.
     *
     * @param payload   codierte Quelle im Format {@code "TYPE:row,col"}
     * @param targetRow Zielzeile (bei Fader: untere Zielzeile)
     * @param targetCol Zielspalte
     * @return {@code true}, wenn erfolgreich verschoben wurde
     */
    public boolean moveMatrixControl(String payload, int targetRow, int targetCol) {
        if (payload == null) {
            return false;
        }
        int sep = payload.indexOf(':');
        if (sep < 0) {
            return false;
        }
        String type = payload.substring(0, sep);
        String[] parts = payload.substring(sep + 1).split(",");
        if (parts.length != 2) {
            return false;
        }
        int srcRow = Integer.parseInt(parts[0]);
        int srcCol = Integer.parseInt(parts[1]);
        int cols = Math.max(1, currentCols);

        if ("FADER".equals(type)) {
            if (!canCreateFaderAt(targetRow, targetCol)) {
                return false;
            }
            int oldSlot = (srcRow + 1) * cols + srcCol;
            int newTopRow = targetRow - 1;
            int newSlot = targetRow * cols + targetCol;
            String oldKey = key(srcRow, srcCol);
            String newKey = key(newTopRow, targetCol);
            if (!faderAnchors.remove(oldKey)) {
                return false;
            }
            String label = faderLabels.remove(oldKey);
            faderAnchors.add(newKey);
            faderLabels.put(newKey, label != null ? label : I18n.get("matrix.fader.default_name"));
            matrixService.moveButton(oldSlot, newSlot, targetRow, targetCol);
            if (midiInputService != null) {
                midiInputService.moveSlotBinding(oldSlot, newSlot);
            }
            rebuildGridCells();
            return true;
        }

        int oldSlot = srcRow * cols + srcCol;
        int newSlot = targetRow * cols + targetCol;
        if (oldSlot == newSlot) {
            return false;
        }
        if ("ENCODER".equals(type)) {
            String oldKey = key(srcRow, srcCol);
            String newKey = key(targetRow, targetCol);
            if (!encoderAnchors.remove(oldKey)) {
                return false;
            }
            String label = encoderLabels.remove(oldKey);
            encoderAnchors.add(newKey);
            encoderLabels.put(newKey, label != null ? label : I18n.get("matrix.encoder.default_name"));
            matrixService.moveButton(oldSlot, newSlot, targetRow, targetCol);
            if (midiInputService != null) {
                midiInputService.moveSlotBinding(oldSlot, newSlot);
            }
            rebuildGridCells();
            return true;
        }
        if ("SOUND2LIGHT".equals(type)) {
            String oldKey = key(srcRow, srcCol);
            String newKey = key(targetRow, targetCol);
            if (!sound2LightAnchors.remove(oldKey)) {
                return false;
            }
            sound2LightAnchors.add(newKey);
            if (midiInputService != null) {
                midiInputService.moveSlotBinding(oldSlot, newSlot);
            }
            rebuildGridCells();
            return true;
        }
        if ("BUTTON".equals(type)) {
            boolean moved = matrixService.moveButton(oldSlot, newSlot, targetRow, targetCol);
            if (moved && midiInputService != null) {
                midiInputService.moveSlotBinding(oldSlot, newSlot);
            }
            rebuildGridCells();
            return moved;
        }
        return false;
    }

    private void installDropTarget(Node targetNode, int row, int col) {
        targetNode.setOnDragOver(e -> {
            Dragboard db = e.getDragboard();
            if (db.hasContent(MOVE_CONTROL_FORMAT)) {
                String payload = (String) db.getContent(MOVE_CONTROL_FORMAT);
                if (canMoveControlTo(payload, row, col)) {
                    e.acceptTransferModes(TransferMode.MOVE);
                    if (!targetNode.getStyleClass().contains("matrix-slot-drag-hover")) {
                        targetNode.getStyleClass().add("matrix-slot-drag-hover");
                    }
                }
                e.consume();
                return;
            }
            if (db.hasContent(ProjectExplorerView.EXPLORER_ITEM_FORMAT) || db.hasString()) {
                e.acceptTransferModes(TransferMode.COPY_OR_MOVE);
                if (!targetNode.getStyleClass().contains("matrix-slot-drag-hover")) {
                    targetNode.getStyleClass().add("matrix-slot-drag-hover");
                }
            }
            e.consume();
        });

        targetNode.setOnDragExited(e -> {
            targetNode.getStyleClass().remove("matrix-slot-drag-hover");
            e.consume();
        });

        targetNode.setOnDragDropped(e -> {
            targetNode.getStyleClass().remove("matrix-slot-drag-hover");
            Dragboard db = e.getDragboard();
            if (db.hasContent(MOVE_CONTROL_FORMAT)) {
                String payload = (String) db.getContent(MOVE_CONTROL_FORMAT);
                boolean moved = moveMatrixControl(payload, row, col);
                e.setDropCompleted(moved);
                e.consume();
                return;
            }
            String draggedId = (String) (db.hasContent(ProjectExplorerView.EXPLORER_ITEM_FORMAT)
                    ? db.getContent(ProjectExplorerView.EXPLORER_ITEM_FORMAT)
                    : db.getString());
            AppLogger.info("[MATRIX-DND] Drop auf (" + row + "," + col + ") draggedId=" + draggedId);
            boolean success = false;
            if (draggedId != null) {
                ExplorerItem item = explorerService.findItemById(draggedId);
                AppLogger.info("[MATRIX-DND] Gefundenes Item: " + (item != null ? item.getName() + " (" + item.getType() + ")" : "null"));
                if (item != null && (item.getType() == ExplorerItemType.PRESET
                        || item.getType() == ExplorerItemType.CUELIST
                        || item.getType() == ExplorerItemType.EFFECT)) {
                    assignExplorerItemToSlot(row, col, item);
                    success = true;
                }
            }
            e.setDropCompleted(success);
            e.consume();
        });
    }

    /**
     * Weist ein {@link ExplorerItem} einem Raster-Slot zu und erzeugt dort einen Flash-Button.
     *
     * @param row  Zeilenindex
     * @param col  Spaltenindex
     * @param item das zugewiesene Explorer-Element
     */
    public void assignExplorerItemToSlot(int row, int col, ExplorerItem item) {
        Objects.requireNonNull(item, "item darf nicht null sein");
        int rows = Math.max(1, currentRows);
        int cols = Math.max(1, currentCols);
        int slotIndex = row * cols + col;
        boolean isScene = item.getId().startsWith("scene-")
                || item.getType() == ExplorerItemType.PRESET;
        MatrixTargetType targetType = isScene
                ? MatrixTargetType.SCENE
                : ((item.getType() == ExplorerItemType.CUELIST || item.getType() == ExplorerItemType.EFFECT)
                ? MatrixTargetType.CHASER
                : MatrixTargetType.SCENE);

        MatrixGridDefinition currentGrid = matrixService.getGrid();
        if (slotIndex >= currentGrid.getRows() * currentGrid.getCols()) {
            MatrixGridDefinition expanded = new MatrixGridDefinition(
                    Math.max(rows, currentGrid.getRows()),
                    Math.max(cols, currentGrid.getCols())
            );
            int expandedTotal = expanded.getRows() * expanded.getCols();
            for (MatrixButtonDefinition existing : currentGrid.getButtons().values()) {
                if (existing.index() < expandedTotal) {
                    expanded.setButton(existing);
                }
            }
            matrixService.setGrid(expanded);
        }

        matrixService.assignTarget(slotIndex, targetType, item.getId(), item.getName());
        matrixService.setTriggerMode(slotIndex, MatrixTriggerMode.FLASH);
        rebuildGridCells();
    }

    /**
     * Aktiviert den Matrix-Button beim Drücken/Halten.
     *
     * @param index der Button-Index
     */
    public void pressSlotButton(int index) {
        matrixService.pressButton(index);
    }

    /**
     * Deaktiviert den Matrix-Button beim Loslassen.
     *
     * @param index der Button-Index
     */
    public void releaseSlotButton(int index) {
        matrixService.releaseButton(index);
    }

    /**
     * Entfernt die Belegung des Matrix-Buttons am angegebenen Index und stellt die leere Outline wieder her.
     *
     * @param index der Button-Index
     */
    public void clearSlotButton(int index) {
        matrixService.clearButton(index);
        rebuildGridCells();
    }

    /**
     * Gibt eine unveränderliche Liste aller zugewiesenen Matrix-Buttons zurück.
     *
     * @return Liste der {@link Button}-Instanzen
     */
    public List<Button> getAssignedButtons() {
        return Collections.unmodifiableList(assignedButtons);
    }

    /**
     * Gibt das Outline-Raster zurück.
     *
     * @return das {@link GridPane}
     */
    public GridPane getSlotGrid() {
        return slotGrid;
    }

    /**
     * Gibt eine unveränderliche Liste aller gerenderten Outline-Slots zurück.
     *
     * @return Liste der {@link Region}-Slots
     */
    public List<Region> getSlotNodes() {
        return Collections.unmodifiableList(slotNodes);
    }

    /**
     * Gibt den linken Hauptarbeitsbereich zurück.
     *
     * @return die {@link StackPane}
     */
    public StackPane getMainArea() {
        return mainArea;
    }

    /**
     * Gibt den rechten Project Explorer zurück.
     *
     * @return der {@link ProjectExplorerView}
     */
    public ProjectExplorerView getProjectExplorerView() {
        return projectExplorerView;
    }

    /**
     * Gibt den zugrunde liegenden MatrixService zurück.
     *
     * @return der {@link MatrixService}
     */
    public MatrixService getMatrixService() {
        return matrixService;
    }

    /**
     * Gibt den ProjectExplorerService zurück.
     *
     * @return der {@link ProjectExplorerService}
     */
    public ProjectExplorerService getProjectExplorerService() {
        return explorerService;
    }
}
