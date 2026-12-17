package de.exit.jdmx.ui.matrix;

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
import de.exit.jdmx.ui.icon.LucideIcon;
import de.exit.jdmx.ui.stage.ProjectExplorerView;
import de.exit.jdmx.ui.theme.StudioTheme;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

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
     * @param explorerService der ExplorerService (darf nicht {@code null} sein)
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

        for (int row = 0; row < currentRows; row++) {
            for (int col = 0; col < currentCols; col++) {
                int slotIndex = row * currentCols + col;
                MatrixButtonDefinition def = matrixService.getGrid().getButtons().get(slotIndex);
                if (def != null && def.targetType() != MatrixTargetType.NONE) {
                    Button padBtn = createPadButton(def);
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
                    installDropTarget(slotOutline, row, col);
                    slotNodes.add(slotOutline);
                    slotGrid.add(slotOutline, col, row);
                }
            }
        }
    }

    private Button createPadButton(MatrixButtonDefinition def) {
        Button padButton = new Button(def.name());
        padButton.setPrefSize(BUTTON_SIZE, BUTTON_SIZE);
        padButton.setMinSize(BUTTON_SIZE, BUTTON_SIZE);
        padButton.setMaxSize(BUTTON_SIZE, BUTTON_SIZE);
        padButton.setWrapText(true);
        padButton.setUserData(def.index());
        padButton.getStyleClass().add("matrix-pad-btn");

        padButton.setOnMousePressed(e -> {
            if (e.isPrimaryButtonDown()) {
                pressSlotButton(def.index());
            }
        });
        padButton.setOnMouseReleased(e -> releaseSlotButton(def.index()));

        padButton.setOnContextMenuRequested(e -> {
            if (padButton.getScene() != null && padButton.getScene().getWindow() != null) {
                MatrixButtonContextMenu menu = new MatrixButtonContextMenu();
                menu.setOnMidiLearnRequested(() ->
                        midiInputService.startLearn(def.index(), binding ->
                                javafx.application.Platform.runLater(menu::markMidiLearned)));
                menu.setOnLearnCancelled(midiInputService::cancelLearn);
                menu.setOnDeleteRequested(() -> clearSlotButton(def.index()));
                menu.showMenu(padButton.getScene().getWindow(), e.getScreenX(), e.getScreenY());
            }
            e.consume();
        });

        return padButton;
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

    private void installDropTarget(Node targetNode, int row, int col) {
        targetNode.setOnDragOver(e -> {
            Dragboard db = e.getDragboard();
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
    public ProjectExplorerService getExplorerService() {
        return explorerService;
    }
}
