package de.exit.jdmx.ui.component;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.Cursor;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.StrokeLineCap;

import java.util.function.IntConsumer;

/**
 * Dreh-Encoder im Daslight-Stil (0–255) mit äußerem 270°-Ring, leuchtendem Farbbogen,
 * dunklem Drehknopf und Zeiger-Indikator.
 */
public class HardwareEncoder extends Pane {

    private static final double START_ANGLE_DEG = 225.0;
    private static final double TOTAL_SWEEP_DEG = -270.0;
    private static final double DRAG_SENSITIVITY_PX = 160.0;

    private final IntegerProperty minValue = new SimpleIntegerProperty(0);
    private final IntegerProperty maxValue = new SimpleIntegerProperty(255);
    private final IntegerProperty defaultValue = new SimpleIntegerProperty(0);
    private final IntegerProperty value = new SimpleIntegerProperty(0);
    private final BooleanProperty dragging = new SimpleBooleanProperty(false);
    private final ObjectProperty<Color> accentColor = new SimpleObjectProperty<>(Color.web("#38BDF8"));

    private final Circle outerTrackBg = new Circle();
    private final Arc trackArc = new Arc();
    private final Arc valueArc = new Arc();
    private final Circle innerKnob = new Circle();
    private final Line pointerLine = new Line();

    private IntConsumer onValueChanged;
    private double dragStartY = 0.0;
    private int dragStartValue = 0;

    /**
     * Erstellt einen neuen {@link HardwareEncoder} mit Standardbereich {@code 0..255}.
     */
    public HardwareEncoder() {
        getStyleClass().add("hardware-encoder");
        setMinSize(64, 64);
        setPrefSize(96, 96);

        outerTrackBg.setFill(Color.web("#0A0A0C"));
        outerTrackBg.setStroke(Color.web("#27272A"));
        outerTrackBg.setStrokeWidth(1.0);

        trackArc.setType(ArcType.OPEN);
        trackArc.setFill(Color.TRANSPARENT);
        trackArc.setStroke(Color.web("#18181C"));
        trackArc.setStrokeWidth(7.0);
        trackArc.setStrokeLineCap(StrokeLineCap.ROUND);
        trackArc.setStartAngle(START_ANGLE_DEG);
        trackArc.setLength(TOTAL_SWEEP_DEG);

        valueArc.setType(ArcType.OPEN);
        valueArc.setFill(Color.TRANSPARENT);
        valueArc.setStroke(accentColor.get());
        valueArc.setStrokeWidth(7.0);
        valueArc.setStrokeLineCap(StrokeLineCap.ROUND);
        valueArc.setStartAngle(START_ANGLE_DEG);
        valueArc.setLength(0.0);

        innerKnob.setFill(Color.web("#222226"));
        innerKnob.setStroke(Color.web("#38383E"));
        innerKnob.setStrokeWidth(1.2);
        innerKnob.setCursor(Cursor.HAND);

        pointerLine.setStroke(accentColor.get());
        pointerLine.setStrokeWidth(3.0);
        pointerLine.setStrokeLineCap(StrokeLineCap.ROUND);
        pointerLine.setMouseTransparent(true);

        getChildren().addAll(outerTrackBg, trackArc, valueArc, innerKnob, pointerLine);

        accentColor.addListener((obs, oldColor, newColor) -> {
            Color c = newColor != null ? newColor : Color.web("#38BDF8");
            valueArc.setStroke(c);
            pointerLine.setStroke(c);
        });

        value.addListener((obs, oldVal, newVal) -> {
            int clamped = clampValue(newVal.intValue());
            if (clamped != newVal.intValue()) {
                value.set(clamped);
                return;
            }
            requestLayout();
            if (onValueChanged != null && oldVal.intValue() != clamped) {
                onValueChanged.accept(clamped);
            }
        });

        setupMouseInteractions();
    }

    private void setupMouseInteractions() {
        innerKnob.setOnMousePressed(e -> {
            if (e.getButton() != MouseButton.PRIMARY) {
                return;
            }
            if (e.getClickCount() == 2) {
                setValue(defaultValue.get());
                e.consume();
                return;
            }
            dragging.set(true);
            dragStartY = e.getScreenY();
            dragStartValue = getValue();
            e.consume();
        });

        innerKnob.setOnMouseDragged(e -> {
            if (!dragging.get()) {
                return;
            }
            double dy = dragStartY - e.getScreenY();
            double sensitivity = e.isShiftDown() ? DRAG_SENSITIVITY_PX * 2.5 : DRAG_SENSITIVITY_PX;
            int min = minValue.get();
            int max = Math.max(min + 1, maxValue.get());
            int delta = (int) Math.round((dy / sensitivity) * (max - min));
            setValue(dragStartValue + delta);
            e.consume();
        });

        innerKnob.setOnMouseReleased(e -> {
            dragging.set(false);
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

        double cx = w / 2.0;
        double cy = h / 2.0;
        double size = Math.min(w, h);
        double outerRadius = Math.max(20.0, size * 0.45);
        double arcRadius = outerRadius - 6.0;
        double knobRadius = Math.max(12.0, arcRadius - 7.5);

        outerTrackBg.setCenterX(cx);
        outerTrackBg.setCenterY(cy);
        outerTrackBg.setRadius(outerRadius);

        trackArc.setCenterX(cx);
        trackArc.setCenterY(cy);
        trackArc.setRadiusX(arcRadius);
        trackArc.setRadiusY(arcRadius);

        int min = minValue.get();
        int max = Math.max(min + 1, maxValue.get());
        double norm = Math.max(0.0, Math.min(1.0, (double) (getValue() - min) / (max - min)));
        double sweep = TOTAL_SWEEP_DEG * norm;

        valueArc.setCenterX(cx);
        valueArc.setCenterY(cy);
        valueArc.setRadiusX(arcRadius);
        valueArc.setRadiusY(arcRadius);
        valueArc.setStartAngle(START_ANGLE_DEG);
        valueArc.setLength(sweep);

        innerKnob.setCenterX(cx);
        innerKnob.setCenterY(cy);
        innerKnob.setRadius(knobRadius);

        // Zeiger-Strich vom Innenbereich bis kurz vor den Rand des Drehknopfs
        double angleDeg = START_ANGLE_DEG + sweep;
        double angleRad = Math.toRadians(angleDeg);
        double rStart = knobRadius * 0.25;
        double rEnd = knobRadius - 3.5;

        pointerLine.setStartX(cx + Math.cos(angleRad) * rStart);
        pointerLine.setStartY(cy - Math.sin(angleRad) * rStart);
        pointerLine.setEndX(cx + Math.cos(angleRad) * rEnd);
        pointerLine.setEndY(cy - Math.sin(angleRad) * rEnd);
    }

    private int clampValue(int val) {
        int min = minValue.get();
        int max = Math.max(min, maxValue.get());
        return Math.max(min, Math.min(max, val));
    }

    /**
     * Liefert den aktuellen Encoder-Wert ({@code 0..255}).
     *
     * @return aktueller Wert
     */
    public int getValue() {
        return value.get();
    }

    /**
     * Setzt den Encoder-Wert (begrenzt auf {@code minValue..maxValue}).
     *
     * @param newValue neuer Wert
     */
    public void setValue(int newValue) {
        value.set(clampValue(newValue));
    }

    /**
     * Liefert die beobachtbare Wert-Property.
     *
     * @return {@link IntegerProperty} des Werts
     */
    public IntegerProperty valueProperty() {
        return value;
    }

    /**
     * Setzt die Akzentfarbe für den Leuchtbogen und die Zeigerlinie.
     *
     * @param color Akzentfarbe
     */
    public void setAccentColor(Color color) {
        accentColor.set(color);
    }

    /**
     * Registriert einen Callback bei Wertänderungen.
     *
     * @param handler Callback mit neuem Wert
     */
    public void setOnValueChanged(IntConsumer handler) {
        this.onValueChanged = handler;
    }

    /**
     * Liefert den Bogen für Layout- und Unit-Tests.
     *
     * @return aktiver Wert-Bogen
     */
    Arc getValueArc() {
        return valueArc;
    }

    /**
     * Liefert den inneren Drehknopf für Unit-Tests.
     *
     * @return innerer Drehknopf
     */
    Circle getInnerKnob() {
        return innerKnob;
    }
}
