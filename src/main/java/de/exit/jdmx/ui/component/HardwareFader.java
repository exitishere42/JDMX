package de.exit.jdmx.ui.component;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * Eigenständiger Hardware-Fader im Licht-/Mischpult-Stil (0–255).
 * <p>
 * Bietet einen vertieften Fader-Slot mit Skalen-Teilstrichen, eine zentrierte 3D-Fader-Kappe
 * mit geprägten Grip-Rillen und mittiger Ableselinie sowie präzises Maus-Dragging,
 * Mausrad-Feinsteuerung und Doppelklick-Reset.
 * </p>
 */
public class HardwareFader extends Pane {

    /**
     * Visueller Stil des Faders.
     */
    public enum FaderStyle {
        /** Klassischer Licht-/Mischpult-Fader mit 3D-Kappe und Grip-Rillen. */
        HARDWARE,
        /** Minimalistischer Flat-Slider mit abgerundetem Pill-Griff im Daslight-5-Stil. */
        DASLIGHT
    }

    /** Breite der Fader-Kappe (Hardware-Stil) in Pixeln. */
    public static final double CAP_WIDTH = 28.0;
    /** Höhe der Fader-Kappe (Hardware-Stil) in Pixeln. */
    public static final double CAP_HEIGHT = 40.0;
    /** Breite des vertieften Slots (Hardware-Stil) in Pixeln. */
    public static final double SLOT_WIDTH = 8.0;

    private static final double DASLIGHT_CAP_WIDTH = 27.0;
    private static final double DASLIGHT_CAP_HEIGHT = 34.0;
    private static final double DASLIGHT_SLOT_WIDTH = 6.5;

    private static final int TICK_COUNT = 11;

    private FaderStyle faderStyle = FaderStyle.HARDWARE;

    private final IntegerProperty minValue = new SimpleIntegerProperty(0);
    private final IntegerProperty maxValue = new SimpleIntegerProperty(255);
    private final IntegerProperty defaultValue = new SimpleIntegerProperty(0);
    private final IntegerProperty value = new SimpleIntegerProperty(0);
    private final BooleanProperty dragging = new SimpleBooleanProperty(false);

    private final Canvas ticksCanvas = new Canvas();
    private final Region trackSlot = new Region();
    private final Region activeFill = new Region();
    private final VBox faderCap = new VBox(3);
    private final List<Region> gripGrooves = new ArrayList<>();
    private final Region centerIndicatorLine = new Region();

    private IntConsumer onValueChanged;
    private double dragGrabOffsetY = 0.0;
    private double lastTicksW = -1;
    private double lastTicksH = -1;
    private FaderStyle lastTicksStyle = null;

    /**
     * Erstellt einen neuen {@link HardwareFader} mit Standardbereich {@code 0..255}.
     */
    public HardwareFader() {
        getStyleClass().add("hardware-fader");
        setMinSize(44, 120);
        setPrefSize(56, 220);

        ticksCanvas.setMouseTransparent(true);
        ticksCanvas.setManaged(false);

        trackSlot.getStyleClass().add("hardware-fader-slot");
        activeFill.getStyleClass().add("hardware-fader-fill");
        activeFill.setMouseTransparent(true);

        buildFaderCap();

        getChildren().addAll(ticksCanvas, trackSlot, activeFill, faderCap);

        value.addListener((obs, oldVal, newVal) -> {
            int clamped = clampValue(newVal.intValue());
            if (clamped != newVal.intValue()) {
                value.set(clamped);
                return;
            }
            if (getWidth() > 0 && getHeight() > 0) {
                updateCapAndFillPosition();
            } else {
                requestLayout();
            }
            if (onValueChanged != null && oldVal.intValue() != clamped) {
                onValueChanged.accept(clamped);
            }
        });

        setupMouseInteractions();
    }

    private void buildFaderCap() {
        faderCap.getStyleClass().add("hardware-fader-cap");
        faderCap.setAlignment(Pos.CENTER);
        faderCap.setMinSize(CAP_WIDTH, CAP_HEIGHT);
        faderCap.setPrefSize(CAP_WIDTH, CAP_HEIGHT);
        faderCap.setMaxSize(CAP_WIDTH, CAP_HEIGHT);

        VBox topGrooves = createGroovePair();
        VBox bottomGrooves = createGroovePair();

        centerIndicatorLine.getStyleClass().add("hardware-fader-center-line");
        centerIndicatorLine.setMinSize(CAP_WIDTH - 6, 2);
        centerIndicatorLine.setPrefSize(CAP_WIDTH - 6, 2);
        centerIndicatorLine.setMaxSize(CAP_WIDTH - 6, 2);

        faderCap.getChildren().addAll(topGrooves, centerIndicatorLine, bottomGrooves);
    }

    private VBox createGroovePair() {
        VBox box = new VBox(2);
        box.setAlignment(Pos.CENTER);
        for (int i = 0; i < 2; i++) {
            Region groove = new Region();
            groove.getStyleClass().add("hardware-fader-grip-groove");
            groove.setMinSize(CAP_WIDTH - 10, 2);
            groove.setPrefSize(CAP_WIDTH - 10, 2);
            groove.setMaxSize(CAP_WIDTH - 10, 2);
            gripGrooves.add(groove);
            box.getChildren().add(groove);
        }
        return box;
    }

    private void setupMouseInteractions() {
        faderCap.setOnMousePressed(e -> {
            if (e.getButton() != MouseButton.PRIMARY) {
                return;
            }
            if (e.getClickCount() == 2) {
                setValue(defaultValue.get());
                e.consume();
                return;
            }
            dragging.set(true);
            if (!faderCap.getStyleClass().contains("dragging")) {
                faderCap.getStyleClass().add("dragging");
            }
            double capCenterY = faderCap.getLayoutY() + getActiveCapHeight() / 2.0;
            double pointerYInFader = e.getY() + faderCap.getLayoutY();
            dragGrabOffsetY = pointerYInFader - capCenterY;
            e.consume();
        });

        faderCap.setOnMouseDragged(e -> {
            if (!dragging.get()) {
                return;
            }
            double pointerYInFader = e.getY() + faderCap.getLayoutY();
            setValue(valueFromLocalY(pointerYInFader - dragGrabOffsetY));
            e.consume();
        });

        faderCap.setOnMouseReleased(e -> {
            dragging.set(false);
            faderCap.getStyleClass().remove("dragging");
            e.consume();
        });

        setOnScroll(e -> {
            int step = e.isShiftDown() ? 5 : 1;
            int delta = e.getDeltaY() > 0 ? step : -step;
            setValue(getValue() + delta);
            e.consume();
        });
    }

    @Override
    protected void layoutChildren() {
        double w = getWidth();
        double h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        double capW = getActiveCapWidth();
        double capH = getActiveCapHeight();
        double slotW = getActiveSlotWidth();

        double centerX = w / 2.0;
        double topCapCenterY = capH / 2.0;
        double bottomCapCenterY = Math.max(topCapCenterY, h - capH / 2.0);
        double travel = Math.max(1.0, bottomCapCenterY - topCapCenterY);

        // Slot zentriert zwischen den extremen Kappen-Mittelpunkten
        double slotTop = topCapCenterY - 2.0;
        double slotHeight = travel + 4.0;
        trackSlot.resizeRelocate(centerX - slotW / 2.0, slotTop, slotW, slotHeight);

        // Skalenstriche nur zeichnen, wenn Stil=HARDWARE und links/rechts neben der Kappe genug Platz ist
        boolean showTicks = faderStyle == FaderStyle.HARDWARE && w >= capW + 16.0;
        ticksCanvas.setVisible(showTicks);
        if (showTicks && (Double.compare(lastTicksW, w) != 0 || Double.compare(lastTicksH, h) != 0 || lastTicksStyle != faderStyle)) {
            ticksCanvas.setWidth(w);
            ticksCanvas.setHeight(h);
            ticksCanvas.resizeRelocate(0, 0, w, h);
            GraphicsContext gc = ticksCanvas.getGraphicsContext2D();
            gc.clearRect(0, 0, w, h);
            for (int i = 0; i < TICK_COUNT; i++) {
                double ratio = (double) i / (TICK_COUNT - 1);
                double tickY = bottomCapCenterY - ratio * travel;
                boolean major = (i == 0 || i == 5 || i == 10);
                double tickW = major ? 8.0 : 5.0;
                double gapFromSlot = slotW / 2.0 + 5.0;
                gc.setFill(major ? Color.web("#6B7280") : Color.web("#3A3A3A"));
                gc.fillRect(centerX - gapFromSlot - tickW, tickY - 0.5, tickW, 1.0);
                gc.fillRect(centerX + gapFromSlot, tickY - 0.5, tickW, 1.0);
            }
            lastTicksW = w;
            lastTicksH = h;
            lastTicksStyle = faderStyle;
        } else if (!showTicks) {
            lastTicksStyle = faderStyle;
        }

        // Fader-Kappe exakt dimensionieren (Positionierung übernimmt updateCapAndFillPosition)
        faderCap.setMinSize(capW, capH);
        faderCap.setPrefSize(capW, capH);
        faderCap.setMaxSize(capW, capH);
        updateCapAndFillPosition();
    }

    private void updateCapAndFillPosition() {
        double w = getWidth();
        double h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        double capW = getActiveCapWidth();
        double capH = getActiveCapHeight();
        double slotW = getActiveSlotWidth();

        double centerX = w / 2.0;
        double topCapCenterY = capH / 2.0;
        double bottomCapCenterY = Math.max(topCapCenterY, h - capH / 2.0);
        double travel = Math.max(1.0, bottomCapCenterY - topCapCenterY);
        double slotTop = topCapCenterY - 2.0;
        double slotHeight = travel + 4.0;

        int min = minValue.get();
        int max = Math.max(min + 1, maxValue.get());
        double norm = Math.max(0.0, Math.min(1.0, (double) (getValue() - min) / (max - min)));
        double capCenterY = bottomCapCenterY - norm * travel;

        activeFill.setVisible(true);
        double fillWidth = Math.max(2.0, Math.min(4.0, slotW - 2.0));
        double fillHeight = Math.max(0.0, (slotTop + slotHeight) - capCenterY);
        activeFill.resizeRelocate(centerX - fillWidth / 2.0, capCenterY, fillWidth, fillHeight);

        faderCap.resizeRelocate(centerX - capW / 2.0, capCenterY - capH / 2.0, capW, capH);
    }

    /**
     * Rechnet eine lokale Y-Koordinate im Fader präzise in einen Wert zwischen {@code minValue} und {@code maxValue} um.
     *
     * @param localY lokale Y-Koordinate (0 = oben)
     * @return berechneter und geclampter Wert ({@code 0..255})
     */
    public int valueFromLocalY(double localY) {
        double h = getHeight();
        double capH = getActiveCapHeight();
        double topCapCenterY = capH / 2.0;
        double bottomCapCenterY = Math.max(topCapCenterY + 1.0, h - capH / 2.0);
        double travel = bottomCapCenterY - topCapCenterY;

        double norm = (bottomCapCenterY - localY) / travel;
        norm = Math.max(0.0, Math.min(1.0, norm));

        int min = minValue.get();
        int max = Math.max(min + 1, maxValue.get());
        return clampValue((int) Math.round(min + norm * (max - min)));
    }

    private int clampValue(int val) {
        int min = minValue.get();
        int max = Math.max(min, maxValue.get());
        return Math.max(min, Math.min(max, val));
    }

    private double getActiveCapWidth() {
        return faderStyle == FaderStyle.DASLIGHT ? DASLIGHT_CAP_WIDTH : CAP_WIDTH;
    }

    private double getActiveCapHeight() {
        return faderStyle == FaderStyle.DASLIGHT ? DASLIGHT_CAP_HEIGHT : CAP_HEIGHT;
    }

    private double getActiveSlotWidth() {
        return faderStyle == FaderStyle.DASLIGHT ? DASLIGHT_SLOT_WIDTH : SLOT_WIDTH;
    }

    /**
     * Liefert den aktuellen visuellen Stil des Faders.
     *
     * @return aktiver {@link FaderStyle}
     */
    public FaderStyle getFaderStyle() {
        return faderStyle;
    }

    /**
     * Schaltet den visuellen Stil zwischen {@link FaderStyle#HARDWARE} und {@link FaderStyle#DASLIGHT} um.
     *
     * @param style gewünschter Fader-Stil
     */
    public void setFaderStyle(FaderStyle style) {
        FaderStyle target = style != null ? style : FaderStyle.HARDWARE;
        this.faderStyle = target;
        if (target == FaderStyle.DASLIGHT) {
            if (!getStyleClass().contains("hardware-fader-daslight")) {
                getStyleClass().add("hardware-fader-daslight");
            }
            for (Region groove : gripGrooves) {
                groove.setVisible(false);
                groove.setManaged(false);
            }
            centerIndicatorLine.setMinSize(DASLIGHT_CAP_WIDTH - 8, 2);
            centerIndicatorLine.setPrefSize(DASLIGHT_CAP_WIDTH - 8, 2);
            centerIndicatorLine.setMaxSize(DASLIGHT_CAP_WIDTH - 8, 2);
            centerIndicatorLine.setVisible(true);
            centerIndicatorLine.setManaged(true);
        } else {
            getStyleClass().remove("hardware-fader-daslight");
            for (Region groove : gripGrooves) {
                groove.setVisible(true);
                groove.setManaged(true);
            }
            centerIndicatorLine.setMinSize(CAP_WIDTH - 6, 2);
            centerIndicatorLine.setPrefSize(CAP_WIDTH - 6, 2);
            centerIndicatorLine.setMaxSize(CAP_WIDTH - 6, 2);
            centerIndicatorLine.setVisible(true);
            centerIndicatorLine.setManaged(true);
        }
        requestLayout();
    }

    /**
     * Liefert den aktuellen Fader-Wert (Standard {@code 0..255}).
     *
     * @return aktueller Wert
     */
    public int getValue() {
        return value.get();
    }

    /**
     * Setzt den Fader-Wert (begrenzt auf {@code minValue..maxValue}).
     *
     * @param newValue neuer Fader-Wert
     */
    public void setValue(int newValue) {
        value.set(clampValue(newValue));
    }

    /**
     * Liefert die beobachtbare Wert-Property für JavaFX-Bindings.
     *
     * @return {@link IntegerProperty} des Werts
     */
    public IntegerProperty valueProperty() {
        return value;
    }

    /**
     * Liefert den Standardwert für Doppelklick-Reset.
     *
     * @return Standardwert
     */
    public int getDefaultValue() {
        return defaultValue.get();
    }

    /**
     * Setzt den Standardwert für Doppelklick-Reset.
     *
     * @param defaultVal neuer Standardwert
     */
    public void setDefaultValue(int defaultVal) {
        this.defaultValue.set(clampValue(defaultVal));
    }

    /**
     * Gibt an, ob der Fader aktuell mit der Maus gezogen wird.
     *
     * @return {@code true} während des Ziehens
     */
    public boolean isDragging() {
        return dragging.get();
    }

    /**
     * Liefert die {@link BooleanProperty} für den Drag-Zustand.
     *
     * @return Dragging-Property
     */
    public BooleanProperty draggingProperty() {
        return dragging;
    }

    /**
     * Registriert einen optionalen Callback bei Wertänderungen.
     *
     * @param handler Callback mit neuem Wert
     */
    public void setOnValueChanged(IntConsumer handler) {
        this.onValueChanged = handler;
    }

    /**
     * Liefert das Slot-Element (für Layout- und Unit-Tests).
     *
     * @return vertiefter Slot
     */
    Region getTrackSlot() {
        return trackSlot;
    }

    /**
     * Liefert die Fader-Kappe (für Layout- und Unit-Tests).
     *
     * @return Fader-Kappe
     */
    VBox getFaderCap() {
        return faderCap;
    }

    /**
     * Liefert die Anzahl der geprägten Grip-Rillen auf der Kappe.
     *
     * @return Anzahl der Grip-Rillen
     */
    int getGripGrooveCount() {
        return gripGrooves.size();
    }

    /**
     * Liefert die mittige Ableselinie der Fader-Kappe.
     *
     * @return zentrale Indikator-Linie
     */
    Region getCenterIndicatorLine() {
        return centerIndicatorLine;
    }
}
