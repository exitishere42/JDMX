package de.exit.jdmx.ui.matrix;

import de.exit.jdmx.core.model.FaderDesign;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.MouseButton;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;

/**
 * Hardware-Fader-Canvas für die Button Matrix im exakten LightDesk-Design ({@code 0..255}).
 * <p>
 * Zeichnet den vertieften {@code #121212}-Slot ({@code 7.5 px}), den aktiven
 * {@code #38BDF8}-Fill ({@code 7.5 px}) unterhalb der Kappe sowie den Control Knob
 * im {@link FaderDesign#HARDWARE}- oder {@link FaderDesign#MODERN}-Stil.
 * Ziehen per Maus funktioniert ausschließlich direkt auf dem Knob.
 * </p>
 */
public class MatrixFaderCanvas extends Canvas {

    private static final double SLOT_W = 7.5;
    private static final double FILL_W = 7.5;
    private static final double KNOB_W = 27.0;
    private static final double TOP_PAD = 18.0;
    private static final double BOTTOM_PAD = 18.0;

    private static final LinearGradient HARDWARE_CAP_GRADIENT = new LinearGradient(
            0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
            new Stop(0.0, Color.web("#3E3E44")),
            new Stop(0.5, Color.web("#28282C")),
            new Stop(1.0, Color.web("#1C1C20"))
    );

    private final IntegerProperty value = new SimpleIntegerProperty(0);
    private FaderDesign faderDesign = FaderDesign.HARDWARE;
    private boolean dragging = false;
    private double dragGrabOffsetY = 0.0;

    /**
     * Erstellt ein neues {@link MatrixFaderCanvas} mit der angegebenen Größe.
     *
     * @param width  Breite in Pixeln
     * @param height Höhe in Pixeln
     */
    public MatrixFaderCanvas(double width, double height) {
        super(width, height);
        setCursor(Cursor.HAND);

        value.addListener((obs, oldV, newV) -> render());
        widthProperty().addListener((obs, oldW, newW) -> render());
        heightProperty().addListener((obs, oldH, newH) -> render());

        setOnMousePressed(e -> handleMousePressed(e.getX(), e.getY(), e.getButton()));
        setOnMouseDragged(e -> handleMouseDragged(e.getX(), e.getY()));
        setOnMouseReleased(e -> handleMouseReleased());
        setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                setValue(0);
            }
        });

        render();
    }

    /**
     * Liefert die Value-Property ({@code 0..255}).
     *
     * @return {@link IntegerProperty}
     */
    public IntegerProperty valueProperty() {
        return value;
    }

    /**
     * Liefert den aktuellen Fader-Wert ({@code 0..255}).
     *
     * @return Wert zwischen 0 und 255
     */
    public int getValue() {
        return value.get();
    }

    /**
     * Setzt den Fader-Wert, geklemmt auf {@code 0..255}.
     *
     * @param newValue neuer Wert
     */
    public void setValue(int newValue) {
        int clamped = Math.max(0, Math.min(255, newValue));
        value.set(clamped);
    }

    /**
     * Liefert das aktive {@link FaderDesign}.
     *
     * @return {@link FaderDesign}
     */
    public FaderDesign getFaderDesign() {
        return faderDesign;
    }

    /**
     * Setzt das {@link FaderDesign} ({@code HARDWARE} oder {@code MODERN}) und zeichnet neu.
     *
     * @param design gewünschtes {@link FaderDesign}
     */
    public void setFaderDesign(FaderDesign design) {
        FaderDesign target = design != null ? design : FaderDesign.HARDWARE;
        if (this.faderDesign != target) {
            this.faderDesign = target;
            render();
        }
    }

    private double getKnobWidth() {
        return KNOB_W;
    }

    private double getKnobHeight() {
        return faderDesign == FaderDesign.MODERN ? 30.0 : 32.0;
    }

    /**
     * Berechnet die Y-Mittelpunktkoordinate des Knobs für einen gegebenen Wert.
     *
     * @param val Wert ({@code 0..255})
     * @return Y-Koordinate
     */
    public double getKnobCenterY(int val) {
        double trackTop = TOP_PAD;
        double trackBottom = Math.max(trackTop + 10.0, getHeight() - BOTTOM_PAD);
        double trackH = trackBottom - trackTop;
        double ratio = Math.max(0.0, Math.min(1.0, val / 255.0));
        return trackBottom - ratio * trackH;
    }

    private int getValueAtKnobCenterY(double centerY) {
        double trackTop = TOP_PAD;
        double trackBottom = Math.max(trackTop + 10.0, getHeight() - BOTTOM_PAD);
        double trackH = trackBottom - trackTop;
        double ratio = (trackBottom - centerY) / trackH;
        return (int) Math.round(Math.max(0.0, Math.min(1.0, ratio)) * 255.0);
    }

    private boolean isPointOnKnob(double x, double y) {
        double colCenterX = getWidth() / 2.0;
        double knobW = getKnobWidth();
        double knobH = getKnobHeight();
        double knobCenterY = getKnobCenterY(getValue());
        double kx = colCenterX - knobW / 2.0;
        double ky = knobCenterY - knobH / 2.0;
        return x >= kx && x <= kx + knobW && y >= ky && y <= ky + knobH;
    }

    void handleMousePressed(double x, double y, MouseButton button) {
        if (button != MouseButton.PRIMARY) {
            return;
        }
        if (!isPointOnKnob(x, y)) {
            return;
        }
        dragging = true;
        dragGrabOffsetY = y - getKnobCenterY(getValue());
        render();
    }

    void handleMouseDragged(double x, double y) {
        if (!dragging) {
            return;
        }
        setValue(getValueAtKnobCenterY(y - dragGrabOffsetY));
    }

    void handleMouseReleased() {
        if (dragging) {
            dragging = false;
            render();
        }
    }

    /**
     * Zeichnet den Fader-Slot, den aktiven Fill und den Control Knob.
     */
    public void render() {
        double w = getWidth();
        double h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        GraphicsContext gc = getGraphicsContext2D();
        gc.clearRect(0, 0, w, h);

        double colCenterX = w / 2.0;
        double trackTop = TOP_PAD;
        double trackBottom = Math.max(trackTop + 10.0, h - BOTTOM_PAD);
        double trackH = trackBottom - trackTop;
        int val = getValue();

        double knobW = getKnobWidth();
        double knobH = getKnobHeight();
        double knobCenterY = getKnobCenterY(val);

        // 1. Vertiefter Slot in der Mitte (#121212 ohne Umrandung)
        gc.setFill(Color.web("#121212"));
        gc.fillRoundRect(colCenterX - SLOT_W / 2.0, trackTop, SLOT_W, trackH, 3, 3);

        // 2. Aktive Fill-Linie unterhalb der Kappe (exakt so dick wie der Slot)
        if (val > 0 && trackBottom > knobCenterY) {
            gc.setFill(Color.web("#38BDF8", 0.78));
            gc.fillRoundRect(colCenterX - FILL_W / 2.0, knobCenterY, FILL_W, trackBottom - knobCenterY, 3, 3);
        }

        // 3. Control Knob (Hardware oder Modern)
        double kx = colCenterX - knobW / 2.0;
        double ky = knobCenterY - knobH / 2.0;
        if (faderDesign == FaderDesign.MODERN) {
            gc.setFill(Color.web(dragging ? "#222228" : "#1A1A1E"));
            gc.fillRoundRect(kx, ky, knobW, knobH, 8, 8);
            gc.setStroke(Color.web(dragging ? "#38BDF8" : "#71717A"));
            gc.setLineWidth(1.0);
            gc.strokeRoundRect(kx + 0.5, ky + 0.5, knobW - 1.0, knobH - 1.0, 8, 8);

            gc.setFill(Color.web(dragging ? "#38BDF8" : "#A1A1AA"));
            gc.fillRect(colCenterX - (knobW - 8.0) / 2.0, knobCenterY - 1.0, knobW - 8.0, 2.0);
        } else {
            gc.setFill(HARDWARE_CAP_GRADIENT);
            gc.fillRoundRect(kx, ky, knobW, knobH, 6, 6);
            gc.setStroke(Color.web("#545454"));
            gc.setLineWidth(1.0);
            gc.strokeRoundRect(kx + 0.5, ky + 0.5, knobW - 1.0, knobH - 1.0, 6, 6);

            double grooveW = Math.max(10.0, knobW - 10.0);
            double gx = colCenterX - grooveW / 2.0;
            for (int g = -2; g <= 2; g++) {
                if (g == 0) {
                    continue;
                }
                double gy = knobCenterY + g * 4.2;
                gc.setFill(Color.web("#101010"));
                gc.fillRect(gx, gy, grooveW, 1.4);
                gc.setFill(Color.web("#484848"));
                gc.fillRect(gx, gy + 1.4, grooveW, 0.8);
            }

            double lineW = Math.max(12.0, knobW - 6.0);
            gc.setFill(Color.web(dragging ? "#38BDF8" : "#F3F4F6"));
            gc.fillRect(colCenterX - lineW / 2.0, knobCenterY - 1.0, lineW, 2.0);
        }
    }
}
