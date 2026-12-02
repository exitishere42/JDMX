package de.exit.jdmx.ui.stage;

import de.exit.jdmx.core.model.ExplorerItem;
import de.exit.jdmx.core.model.ExplorerItemType;
import de.exit.jdmx.service.ProjectExplorerService;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Scale;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * 2D-Arbeitsbereich für die Bühne (Tab 1: Stage & Fixtures).
 * <p>
 * Unterstützt:
 * <ul>
 *     <li>Stufenlosen Mausrad-Zoom (0.5x bis 3.5x), zentriert an der aktuellen Mauszeigerposition</li>
 *     <li>Kamera-Verschiebung (Pan) über Ziehen mit der mittleren Maustaste (Mausrad-Klick)</li>
 *     <li>Platzierung von Scheinwerfern (Fixtures) per Drag & Drop aus dem {@link ProjectExplorerView}
 *         mit automatischer Koordinatenumrechnung (sceneToLocal) auch bei aktivem Zoom und Pan</li>
 *     <li>Nachträgliches freies Verschieben platzierter Scheinwerfer auf der Bühne per Maus</li>
 *     <li>Reaktive Benachrichtigung über den Platzierungs-Callback</li>
 *     <li>Deselektion aller Scheinwerfer beim Klick auf die leere Bühnenfläche</li>
 * </ul>
 * </p>
 */
public class StageCanvasView extends StackPane {

    /** Minimaler Zoomfaktor (50%). */
    public static final double MIN_ZOOM = 0.5;

    /** Maximaler Zoomfaktor (350%). */
    public static final double MAX_ZOOM = 3.5;

    /** Zoom-Schrittfaktor pro Mausrad-Rastung. */
    public static final double ZOOM_FACTOR = 1.15;

    private final Pane stageSurface;
    private final Scale scaleTransform;
    private final List<StageFixtureNode> placedFixtures = new ArrayList<>();
    private final Rectangle selectionRect = new Rectangle();

    private double selectionStartX;
    private double selectionStartY;
    private boolean isSelecting = false;
    private boolean multiSelecting = false;

    private ProjectExplorerService explorerService;
    private BiConsumer<ExplorerItem, Point2D> onFixturePlaced;
    private BiConsumer<ExplorerItem, Point2D> onFixtureMoved;
    private Runnable onFixtureMoveStarted;
    private Runnable onFixturesDeleted;
    private Consumer<StageFixtureNode> onFixtureSelected;
    private Consumer<StageFixtureNode> onFixtureNodeAdded;
    private Runnable onSelectionCleared;

    // Zustand für Kamera-Verschiebung (Pan) mit mittlerer Maustaste
    private double panStartMouseX;
    private double panStartMouseY;
    private double panStartTranslateX;
    private double panStartTranslateY;
    private boolean isPanning = false;

    public StageCanvasView() {
        this(new ProjectExplorerService());
    }

    public StageCanvasView(ProjectExplorerService explorerService) {
        this.explorerService = explorerService;

        getStyleClass().add("stage-canvas-view");
        setMinHeight(150.0);
        setAlignment(Pos.TOP_LEFT);

        // Ansicht auf die Canvas-Größe beschneiden (Clip), damit gezoomte Elemente nicht überlaufen
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        setClip(clip);

        this.stageSurface = new Pane();
        stageSurface.getStyleClass().add("stage-surface-pane");

        // Skalierungstransformation mit festem Ursprung (0, 0)
        this.scaleTransform = new Scale(1.0, 1.0, 0.0, 0.0);
        stageSurface.getTransforms().add(scaleTransform);

        // Auswahl-Rechteck (Rubber-Band / Marquee Selection im JDMX-Stil mit 4px Rundung)
        selectionRect.getStyleClass().add("stage-marquee-selection");
        selectionRect.setArcWidth(8);  // 4px Radius
        selectionRect.setArcHeight(8); // 4px Radius
        selectionRect.setVisible(false);
        selectionRect.setMouseTransparent(true);
        stageSurface.getChildren().add(selectionRect);

        // Rechteck-Mehrfachauswahl & Deselektierung auf dem leeren Bühnenhintergrund
        setupSelectionInteractions();

        setupNavigation();
        setupDropTarget();
        setupKeyboardInteractions();

        getChildren().add(stageSurface);
    }

    private void setupSelectionInteractions() {
        stageSurface.setOnMousePressed(event -> {
            if (event.getTarget() == stageSurface && event.getButton() == MouseButton.PRIMARY) {
                isSelecting = true;
                Point2D local = stageSurface.sceneToLocal(event.getSceneX(), event.getSceneY());
                selectionStartX = local.getX();
                selectionStartY = local.getY();

                selectionRect.setX(selectionStartX);
                selectionRect.setY(selectionStartY);
                selectionRect.setWidth(0);
                selectionRect.setHeight(0);
                selectionRect.setVisible(true);
                selectionRect.toFront();

                if (!event.isShiftDown() && !event.isControlDown() && !event.isShortcutDown()) {
                    deselectAll();
                }
                event.consume();
            }
        });

        stageSurface.setOnMouseDragged(event -> {
            if (isSelecting && event.getButton() == MouseButton.PRIMARY) {
                Point2D local = stageSurface.sceneToLocal(event.getSceneX(), event.getSceneY());
                double curX = local.getX();
                double curY = local.getY();

                double minX = Math.min(selectionStartX, curX);
                double minY = Math.min(selectionStartY, curY);
                double width = Math.abs(curX - selectionStartX);
                double height = Math.abs(curY - selectionStartY);

                selectionRect.setX(minX);
                selectionRect.setY(minY);
                selectionRect.setWidth(width);
                selectionRect.setHeight(height);

                // Live Kollisionsprüfung mit den Gehäusen aller Fixtures (unter Multiselect-Flag)
                multiSelecting = true;
                try {
                    for (StageFixtureNode node : placedFixtures) {
                        double fx = node.getLayoutX();
                        double fy = node.getLayoutY();
                        double fw = StageFixtureNode.SQUARE_SIZE;
                        double fh = StageFixtureNode.SQUARE_SIZE;

                        boolean intersects = (fx < minX + width && fx + fw > minX &&
                                              fy < minY + height && fy + fh > minY);
                        node.setSelected(intersects);
                    }
                } finally {
                    multiSelecting = false;
                }
                event.consume();
            }
        });

        stageSurface.setOnMouseReleased(event -> {
            if (isSelecting && event.getButton() == MouseButton.PRIMARY) {
                isSelecting = false;
                selectionRect.setVisible(false);
                event.consume();
            }
        });
    }

    private void setupNavigation() {
        // 1. Stufenloser Mausrad-Zoom zentriert am Mauszeiger
        setOnScroll((ScrollEvent event) -> {
            double delta = event.getDeltaY();
            if (delta == 0) {
                return;
            }
            double factor = delta > 0 ? ZOOM_FACTOR : (1.0 / ZOOM_FACTOR);
            zoomAt(event.getX(), event.getY(), factor);
            event.consume();
        });

        // 2. Kamera-Verschiebung (Pan) mit mittlerer Maustaste
        addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if (event.getButton() == MouseButton.MIDDLE) {
                isPanning = true;
                panStartMouseX = event.getX();
                panStartMouseY = event.getY();
                panStartTranslateX = stageSurface.getTranslateX();
                panStartTranslateY = stageSurface.getTranslateY();
                setCursor(Cursor.MOVE);
                event.consume();
            }
        });

        addEventFilter(MouseEvent.MOUSE_DRAGGED, event -> {
            if (isPanning && event.getButton() == MouseButton.MIDDLE) {
                double deltaX = event.getX() - panStartMouseX;
                double deltaY = event.getY() - panStartMouseY;
                stageSurface.setTranslateX(panStartTranslateX + deltaX);
                stageSurface.setTranslateY(panStartTranslateY + deltaY);
                event.consume();
            }
        });

        addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
            if (event.getButton() == MouseButton.MIDDLE) {
                isPanning = false;
                setCursor(Cursor.DEFAULT);
                event.consume();
            }
        });
    }

    /**
     * Führt einen stufenlosen Zoom zentriert an den übergebenen Viewport-Koordinaten aus.
     *
     * @param viewportX Horizontale Mauszeiger-Position im Arbeitsbereich
     * @param viewportY Vertikale Mauszeiger-Position im Arbeitsbereich
     * @param factor    Multiplikativer Skalierungsfaktor (z. B. 1.15 für Hineinzoomen)
     */
    public void zoomAt(double viewportX, double viewportY, double factor) {
        double oldZoom = getZoom();
        double targetZoom = oldZoom * factor;
        double newZoom = Math.min(MAX_ZOOM, Math.max(MIN_ZOOM, targetZoom));
        if (Math.abs(newZoom - oldZoom) < 0.0001) {
            return;
        }

        // Lokaler Bühnenpunkt unter der Maus vor dem Zoomen
        double localX = (viewportX - stageSurface.getTranslateX()) / oldZoom;
        double localY = (viewportY - stageSurface.getTranslateY()) / oldZoom;

        // Neuen Zoom setzen
        setZoom(newZoom);

        // Translation so anpassen, dass (localX, localY) exakt unter (viewportX, viewportY) bleibt
        double newTranslateX = viewportX - (localX * newZoom);
        double newTranslateY = viewportY - (localY * newZoom);
        stageSurface.setTranslateX(newTranslateX);
        stageSurface.setTranslateY(newTranslateY);
    }

    /**
     * Gibt den aktuellen Vergrößerungsfaktor der Bühnenansicht zurück (Standard: 1.0).
     *
     * @return Der Zoomfaktor
     */
    public double getZoom() {
        return scaleTransform.getX();
    }

    /**
     * Setzt den Zoomfaktor der Bühnenansicht (wird zwischen {@link #MIN_ZOOM} und {@link #MAX_ZOOM} begrenzt).
     *
     * @param zoom Der gewünschte Zoomfaktor
     */
    public void setZoom(double zoom) {
        double clamped = Math.min(MAX_ZOOM, Math.max(MIN_ZOOM, zoom));
        scaleTransform.setX(clamped);
        scaleTransform.setY(clamped);
    }

    /**
     * Gibt die aktuelle horizontale Kameraverschiebung zurück.
     *
     * @return Horizontale Verschiebung in Pixeln
     */
    public double getPanX() {
        return stageSurface.getTranslateX();
    }

    /**
     * Gibt die aktuelle vertikale Kameraverschiebung zurück.
     *
     * @return Vertikale Verschiebung in Pixeln
     */
    public double getPanY() {
        return stageSurface.getTranslateY();
    }

    /**
     * Setzt die Kameraverschiebung auf die angegebenen Werte.
     *
     * @param panX Horizontale Zielverschiebung
     * @param panY Vertikale Zielverschiebung
     */
    public void setPan(double panX, double panY) {
        stageSurface.setTranslateX(panX);
        stageSurface.setTranslateY(panY);
    }

    /**
     * Verschiebt die Kamera um die angegebenen Relativwerte.
     *
     * @param deltaX Horizontales Inkrement
     * @param deltaY Vertikales Inkrement
     */
    public void panBy(double deltaX, double deltaY) {
        stageSurface.setTranslateX(stageSurface.getTranslateX() + deltaX);
        stageSurface.setTranslateY(stageSurface.getTranslateY() + deltaY);
    }

    /**
     * Setzt Zoom (1.0x) und Kamera-Position (0, 0) auf die Ausgangsansicht zurück.
     */
    public void resetView() {
        setZoom(1.0);
        setPan(0.0, 0.0);
    }

    private void setupDropTarget() {
        setOnDragOver(event -> {
            Dragboard db = event.getDragboard();
            if (db.hasContent(ProjectExplorerView.EXPLORER_ITEM_FORMAT) || db.hasString()) {
                event.acceptTransferModes(TransferMode.COPY_OR_MOVE);
                if (!getStyleClass().contains("stage-canvas-drag-over")) {
                    getStyleClass().add("stage-canvas-drag-over");
                }
            }
            event.consume();
        });

        setOnDragExited(event -> {
            getStyleClass().remove("stage-canvas-drag-over");
            event.consume();
        });

        setOnDragDropped(event -> {
            getStyleClass().remove("stage-canvas-drag-over");

            Dragboard db = event.getDragboard();
            String itemId = (String) (db.hasContent(ProjectExplorerView.EXPLORER_ITEM_FORMAT)
                    ? db.getContent(ProjectExplorerView.EXPLORER_ITEM_FORMAT)
                    : db.getString());

            if (itemId != null && explorerService != null) {
                ExplorerItem item = explorerService.findItemById(itemId);
                if (item != null && item.getType() == ExplorerItemType.FIXTURE) {
                    Point2D localPoint = stageSurface.sceneToLocal(event.getSceneX(), event.getSceneY());
                    double targetX = Math.max(10, localPoint.getX() - (StageFixtureNode.SQUARE_SIZE / 2.0));
                    double targetY = Math.max(10, localPoint.getY() - (StageFixtureNode.SQUARE_SIZE / 2.0));
                    if (onFixtureMoveStarted != null) {
                        onFixtureMoveStarted.run();
                    }
                    placeFixture(item, targetX, targetY);
                    event.setDropCompleted(true);
                }
            }
            event.consume();
        });
    }

    private final Map<StageFixtureNode, Point2D> multiDragStartPositions = new HashMap<>();

    /**
     * Fügt einen bereits instanziierten Scheinwerferknoten zur Bühne hinzu und initialisiert
     * dessen Selektions- und synchrone Multi-Drag-Handler (für Gehäuse und X/Y-Gizmo).
     *
     * @param node Der hinzuzufügende Bühnenknoten
     */
    public void addFixtureNode(StageFixtureNode node) {
        Objects.requireNonNull(node, "node must not be null");

        // Exklusive Selektion bei manuellem Aufruf (außerhalb von Multiselect-Operationen)
        node.selectedProperty().addListener((obs, oldVal, newVal) -> {
            if (Boolean.TRUE.equals(newVal) && !multiSelecting) {
                for (StageFixtureNode other : placedFixtures) {
                    if (other != node) {
                        other.setSelected(false);
                    }
                }
            }
            if (Boolean.TRUE.equals(newVal) && onFixtureSelected != null) {
                onFixtureSelected.accept(node);
            }
        });

        // Einzelklick- und Additiv-Selektion (Shift/Strg)
        node.setOnFixtureClicked((targetNode, mouseEvent) -> {
            if (mouseEvent.isShiftDown() || mouseEvent.isControlDown() || mouseEvent.isShortcutDown()) {
                multiSelecting = true;
                try {
                    targetNode.setSelected(!targetNode.isSelected());
                } finally {
                    multiSelecting = false;
                }
            } else {
                for (StageFixtureNode other : placedFixtures) {
                    if (other != targetNode) {
                        other.setSelected(false);
                    }
                }
                targetNode.setSelected(true);
            }
        });

        // Multi-Drag Listener für synchrone Bewegungen (Achsen-Pfeile & Gehäuse)
        node.setMultiDragListener(new StageFixtureNode.MultiDragListener() {
            @Override
            public void onMultiDragStart(StageFixtureNode initiator) {
                if (onFixtureMoveStarted != null) {
                    onFixtureMoveStarted.run();
                }
                multiDragStartPositions.clear();
                for (StageFixtureNode f : placedFixtures) {
                    if (f.isSelected()) {
                        multiDragStartPositions.put(f, new Point2D(f.getLayoutX(), f.getLayoutY()));
                    }
                }
                multiDragStartPositions.putIfAbsent(initiator, new Point2D(initiator.getLayoutX(), initiator.getLayoutY()));
            }

            @Override
            public void onMultiDrag(StageFixtureNode initiator, double deltaX, double deltaY) {
                for (Map.Entry<StageFixtureNode, Point2D> entry : multiDragStartPositions.entrySet()) {
                    StageFixtureNode f = entry.getKey();
                    Point2D start = entry.getValue();
                    double newX = Math.max(0, start.getX() + deltaX);
                    double newY = Math.max(0, start.getY() + deltaY);
                    f.setLayoutX(newX);
                    f.setLayoutY(newY);
                    if (f.getFixtureInstance() != null) {
                        f.getFixtureInstance().setStageX(newX);
                        f.getFixtureInstance().setStageY(newY);
                    }
                }
            }

            @Override
            public void onMultiDragEnd(StageFixtureNode initiator) {
                for (StageFixtureNode f : multiDragStartPositions.keySet()) {
                    if (onFixtureMoved != null && f.getItem() != null) {
                        onFixtureMoved.accept(f.getItem(), new Point2D(f.getLayoutX(), f.getLayoutY()));
                    }
                }
                multiDragStartPositions.clear();
            }
        });

        node.setOnDragFinished(() -> {
            if (onFixtureMoved != null && node.getItem() != null) {
                onFixtureMoved.accept(node.getItem(), new Point2D(node.getLayoutX(), node.getLayoutY()));
            }
        });

        placedFixtures.add(node);
        stageSurface.getChildren().add(node);
        selectionRect.toFront();
        if (onFixtureNodeAdded != null) {
            onFixtureNodeAdded.accept(node);
        }
    }

    /**
     * Platziert ein Fixture an den angegebenen Koordinaten auf der 2D-Bühne.
     *
     * @param item Das zu platzierende ExplorerItem
     * @param x    Horizontale Zielposition
     * @param y    Vertikale Zielposition
     * @return Der erzeugte Knoten auf der Bühne
     */
    public StageFixtureNode placeFixture(ExplorerItem item, double x, double y) {
        Objects.requireNonNull(item, "item must not be null");
        StageFixtureNode node = new StageFixtureNode(item, x, y);
        addFixtureNode(node);

        if (onFixturePlaced != null) {
            onFixturePlaced.accept(item, new Point2D(x, y));
        }

        return node;
    }

    /**
     * Entfernt alle platzierten Scheinwerfer von der 2D-Bühne.
     */
    public void clearFixtures() {
        stageSurface.getChildren().removeAll(placedFixtures);
        placedFixtures.clear();
    }

    /**
     * Entfernt ein bestimmtes Fixture anhand seiner Item-ID von der 2D-Bühne.
     *
     * @param itemId Die eindeutige ID des zu entfernenden Elements
     * @return true, falls das Element gefunden und entfernt wurde
     */
    public boolean removeFixture(String itemId) {
        if (itemId == null) {
            return false;
        }
        StageFixtureNode toRemove = null;
        for (StageFixtureNode node : placedFixtures) {
            if (node.getItem() != null && itemId.equals(node.getItem().getId())) {
                toRemove = node;
                break;
            }
        }
        if (toRemove != null) {
            placedFixtures.remove(toRemove);
            stageSurface.getChildren().remove(toRemove);
            return true;
        }
        return false;
    }

    /**
     * Aktualisiert den Anzeigenamen eines Fixtures auf der Bühne anhand seiner Item-ID.
     *
     * @param itemId  Die eindeutige ID des Elements
     * @param newName Der neue Name
     * @return true, falls das Element gefunden und aktualisiert wurde
     */
    public boolean updateFixtureName(String itemId, String newName) {
        if (itemId == null || newName == null || newName.isBlank()) {
            return false;
        }
        for (StageFixtureNode node : placedFixtures) {
            if (node.getItem() != null && itemId.equals(node.getItem().getId())) {
                node.getItem().setName(newName);
                node.updateBadgeName();
                return true;
            }
        }
        return false;
    }

    /**
     * Hebt die Selektion aller platzierten Scheinwerfer auf und blendet deren Badges aus.
     */
    public void deselectAll() {
        for (StageFixtureNode node : placedFixtures) {
            node.setSelected(false);
        }
        if (onSelectionCleared != null) {
            onSelectionCleared.run();
        }
    }

    public void setOnSelectionCleared(Runnable onSelectionCleared) {
        this.onSelectionCleared = onSelectionCleared;
    }

    public void setOnFixtureMoveStarted(Runnable onFixtureMoveStarted) {
        this.onFixtureMoveStarted = onFixtureMoveStarted;
    }

    public List<StageFixtureNode> getPlacedFixtures() {
        return Collections.unmodifiableList(placedFixtures);
    }

    /**
     * Liefert alle aktuell auf der Bühne ausgewählten Scheinwerfer.
     *
     * @return Liste der selektierten Scheinwerferknoten
     */
    public List<StageFixtureNode> getSelectedFixtures() {
        return placedFixtures.stream()
                .filter(StageFixtureNode::isSelected)
                .toList();
    }

    public void setMultiSelecting(boolean multiSelecting) {
        this.multiSelecting = multiSelecting;
    }

    public boolean isMultiSelecting() {
        return multiSelecting;
    }

    /**
     * Wählt eine Menge von Scheinwerfern aus (hebt vorherige Auswahl auf).
     *
     * @param nodes Die auszuwählenden Knoten
     */
    public void selectFixtures(java.util.Collection<StageFixtureNode> nodes) {
        multiSelecting = true;
        try {
            for (StageFixtureNode node : placedFixtures) {
                node.setSelected(nodes != null && nodes.contains(node));
            }
        } finally {
            multiSelecting = false;
        }
    }

    private void setupKeyboardInteractions() {
        setFocusTraversable(true);
        setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.DELETE || event.getCode() == KeyCode.BACK_SPACE) {
                if (deleteSelectedFixtures() > 0) {
                    event.consume();
                }
            }
        });
        stageSurface.addEventHandler(MouseEvent.MOUSE_PRESSED, event -> requestFocus());
    }

    /**
     * Löscht alle aktuell ausgewählten Scheinwerfer von der 2D-Bühne und aus dem ProjectExplorerService.
     *
     * @return Anzahl der gelöschten Scheinwerfer
     */
    public int deleteSelectedFixtures() {
        List<StageFixtureNode> selected = getSelectedFixtures();
        if (selected.isEmpty()) {
            return 0;
        }

        for (StageFixtureNode node : selected) {
            placedFixtures.remove(node);
            stageSurface.getChildren().remove(node);
            if (explorerService != null && node.getItem() != null) {
                explorerService.removeItem(node.getItem().getId());
            }
        }

        if (onFixturesDeleted != null) {
            onFixturesDeleted.run();
        }

        return selected.size();
    }

    public void setOnFixturesDeleted(Runnable onFixturesDeleted) {
        this.onFixturesDeleted = onFixturesDeleted;
    }

    public Runnable getOnFixturesDeleted() {
        return onFixturesDeleted;
    }

    public void setOnFixtureSelected(Consumer<StageFixtureNode> onFixtureSelected) {
        this.onFixtureSelected = onFixtureSelected;
    }

    /**
     * Registriert einen Callback für neu zur Bühne hinzugefügte {@link StageFixtureNode}-Elemente.
     *
     * @param onFixtureNodeAdded Callback mit dem hinzugefügten Knoten
     */
    public void setOnFixtureNodeAdded(Consumer<StageFixtureNode> onFixtureNodeAdded) {
        this.onFixtureNodeAdded = onFixtureNodeAdded;
    }

    public Consumer<StageFixtureNode> getOnFixtureSelected() {
        return onFixtureSelected;
    }

    /**
     * Liefert die aktuell zu steuernden Scheinwerfer.
     * Falls Scheinwerfer selektiert sind, werden diese zurückgegeben;
     * falls keines selektiert ist, alle platzierten Scheinwerfer.
     *
     * @return Liste der zu steuernden Scheinwerferknoten
     */
    public List<StageFixtureNode> getActiveControlledFixtures() {
        List<StageFixtureNode> selected = getSelectedFixtures();
        if (!selected.isEmpty()) {
            return selected;
        }
        return getPlacedFixtures();
    }

    public Rectangle getSelectionRect() {
        return selectionRect;
    }

    public void setOnFixturePlaced(BiConsumer<ExplorerItem, Point2D> onFixturePlaced) {
        this.onFixturePlaced = onFixturePlaced;
    }

    public void setOnFixtureMoved(BiConsumer<ExplorerItem, Point2D> onFixtureMoved) {
        this.onFixtureMoved = onFixtureMoved;
    }

    public BiConsumer<ExplorerItem, Point2D> getOnFixtureMoved() {
        return onFixtureMoved;
    }

    public void setExplorerService(ProjectExplorerService explorerService) {
        this.explorerService = explorerService;
    }

    public ProjectExplorerService getExplorerService() {
        return explorerService;
    }

    public Pane getStageSurface() {
        return stageSurface;
    }

    /**
     * Abwärtskompatible Wrapper-Klasse für zuvor verwendete PlacedFixtureNodes.
     */
    public static class PlacedFixtureNode extends StageFixtureNode {
        public PlacedFixtureNode(ExplorerItem item, double initialX, double initialY) {
            super(item, initialX, initialY);
        }
    }
}
