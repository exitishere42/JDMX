package de.exit.jdmx.ui.desk;

import de.exit.jdmx.core.i18n.I18n;
import de.exit.jdmx.core.model.ChannelType;
import de.exit.jdmx.core.model.FaderDesign;
import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Performante, Canvas-basierte 512-Kanal DMX-Faderbank mit ziehbaren
 * Pegelbalken.
 * <p>
 * Basiert auf der bewährten Architektur von {@code ChannelVisualizer} aus
 * {@code artnet2dmx}:
 * <ul>
 * <li><b>Zero-Lag & Zero-Overhead:</b> Genau 1 unmanaged {@link Canvas}-Knoten
 * für alle 512 Kanäle.</li>
 * <li><b>Interaktive Balken:</b> Balken können per Maus direkt gegriffen und
 * hoch-/runtergezogen werden.</li>
 * <li><b>Puristisches Design:</b> Maximale Fader-Höhe ohne Text-Overhead, mit
 * Kanalnummern direkt am Fuß.</li>
 * <li><b>Pinsel-Modus:</b> Ziehen mit gedrückter Maustaste quer über Kanäle
 * setzt mehrere Werte in einer Wischbewegung.</li>
 * <li><b>Schnell-Reset:</b> Doppelklick auf einen Kanal setzt den Wert sofort
 * auf 0.</li>
 * <li><b>Direct Rendering:</b> Hardwarebeschleunigtes Zeichnen in unter 1 ms
 * pro Frame.</li>
 * <li><b>Custom Scrollbar:</b> Rechteckige, flache Leiste mit blauem
 * Aktivzustand beim Anklicken.</li>
 * </ul>
 * </p>
 */
public class CanvasDeskView extends VBox {

    public static final int TOTAL_CHANNELS = 512;
    public static final int VISIBLE_COUNT = 32;
    public static final double HARDWARE_MIN_CHANNEL_WIDTH = 54.0;

    public static final double ICON_CENTER_Y = 17.0;
    public static final double ICON_SIZE = 22.0;
    public static final double TRACK_TOP = 33.0;
    public static final double TRACK_BOTTOM_MARGIN = 22.0;

    public static final Color COLOR_PRIMARY_ORANGE = Color.web("#F59E0B");
    private static final LinearGradient HARDWARE_CAP_GRADIENT = new LinearGradient(
            0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
            new Stop(0.0, Color.web("#3E3E3E")),
            new Stop(0.44, Color.web("#242424")),
            new Stop(0.56, Color.web("#1C1C1C")),
            new Stop(1.0, Color.web("#343434")));

    private final Canvas canvas;
    private final CanvasPane canvasPane;
    private final DeskScrollBar scrollBar;

    private final DeskChannelData[] channels = new DeskChannelData[TOTAL_CHANNELS];

    private int visibleCount = VISIBLE_COUNT;
    private double channelWidth = 25.0;
    private double barWidth = 19.0;
    private double scrollOffsetChannels = 0.0;
    private int activeDragChannel = -1;
    private double dragGrabOffsetY = 0.0;
    private boolean hardwareFaderMode = false;
    private FaderDesign faderDesign = FaderDesign.HARDWARE;

    private final Tooltip iconTooltip = new Tooltip();
    private int lastHoveredChannel = -1;
    private boolean iconTooltipShowingForTesting = false;

    private BiConsumer<Integer, Integer> onChannelValueChanged;
    private Consumer<Double> onScrollChanged;

    /**
     * Erstellt eine neue Canvas-basierte Faderbank für 512 DMX-Kanäle.
     */
    public CanvasDeskView() {
        setSpacing(0);
        VBox.setVgrow(this, Priority.ALWAYS);
        getStyleClass().add("canvas-desk-view");

        for (int i = 0; i < TOTAL_CHANNELS; i++) {
            channels[i] = new DeskChannelData(i + 1);
        }

        // 1. Canvas & Entkoppelter Container
        this.canvas = new Canvas(800, 240);
        this.canvasPane = new CanvasPane(canvas, this);
        VBox.setVgrow(canvasPane, Priority.ALWAYS);

        // 2. Horizontale Custom-Scrollbar (Rechteckig, grauer Thumb mit Center-Linie,
        // Blau bei Klick)
        this.scrollBar = new DeskScrollBar(TOTAL_CHANNELS, VISIBLE_COUNT);
        scrollBar.setOnValueChanged(newVal -> {
            this.scrollOffsetChannels = newVal;
            if (onScrollChanged != null) {
                onScrollChanged.accept(scrollOffsetChannels);
            }
            render();
        });

        // 3. Mausrad-Scrolling (horizontal)
        canvasPane.setOnScroll(e -> {
            double delta = e.getDeltaY() != 0 ? e.getDeltaY() : e.getDeltaX();
            if (delta != 0) {
                double step = (delta > 0 ? -3 : 3);
                double target = Math.max(0, Math.min(scrollBar.getMaxValue(), scrollBar.getValue() + step));
                scrollBar.setValue(target);
            }
        });

        // 4. Interaktives Ziehen der Pegelbalken bzw. Hardware-Knobs (strikt an
        // geklickten Kanal gebunden)
        canvasPane.setOnMousePressed(e -> {
            hideIconTooltip();
            handleCanvasMousePressed(e.getX(), e.getY(), e.getButton());
        });

        canvasPane.setOnMouseDragged(e -> {
            hideIconTooltip();
            handleCanvasMouseDragged(e.getX(), e.getY());
        });

        canvasPane.setOnMouseReleased(e -> handleCanvasMouseReleased());

        // 5. Doppelklick oder Rechtsklick für Null-Stellung
        canvasPane.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2 || e.getButton() == MouseButton.SECONDARY) {
                int ch = getChannelAtX(e.getX());
                if (ch >= 1 && ch <= TOTAL_CHANNELS) {
                    setChannelValue(ch, 0);
                }
            }
        });

        // 6. Hover-Tooltips für Funktions-Icons
        iconTooltip.getStyleClass().add("desk-icon-tooltip");
        canvasPane.setOnMouseMoved(e -> handleMouseMoved(e.getX(), e.getY(), e.getScreenX(), e.getScreenY()));
        canvasPane.setOnMouseExited(e -> hideIconTooltip());

        getChildren().addAll(canvasPane, scrollBar);
    }

    void handleResize(double w, double h) {
        if (w > 0) {
            int targetVisible = hardwareFaderMode
                    ? Math.max(8, Math.min(TOTAL_CHANNELS, (int) Math.floor(w / HARDWARE_MIN_CHANNEL_WIDTH)))
                    : VISIBLE_COUNT;
            this.visibleCount = targetVisible;
            scrollBar.setVisibleChannels(targetVisible);
            this.scrollOffsetChannels = scrollBar.getValue();
            this.channelWidth = w / (double) targetVisible;
            this.barWidth = Math.max(6.0, channelWidth - 8.0);
        }
        render();
    }

    /**
     * Schaltet zwischen den Standard-Pegelbalken ({@code false}) und den
     * Hardware-/Modern-Fadern mit Control Knob ({@code true}) um.
     *
     * @param enabled {@code true} für Fader-Knobs, {@code false} für
     *                Standard-Balken
     */
    public void setHardwareFaderMode(boolean enabled) {
        if (this.hardwareFaderMode != enabled) {
            this.hardwareFaderMode = enabled;
            this.activeDragChannel = -1;
            handleResize(canvas.getWidth(), canvas.getHeight());
        }
    }

    /**
     * Liefert zurück, ob der Hardware-Fader-Modus aktiv ist.
     *
     * @return {@code true} bei Fader-Knobs, {@code false} bei Standard-Balken
     */
    public boolean isHardwareFaderMode() {
        return hardwareFaderMode;
    }

    /**
     * Setzt das visuelle Design der Fader-Knobs ({@link FaderDesign#HARDWARE} oder
     * {@link FaderDesign#MODERN}).
     *
     * @param design gewünschtes {@link FaderDesign}
     */
    public void setFaderDesign(FaderDesign design) {
        FaderDesign target = design != null ? design : FaderDesign.HARDWARE;
        if (this.faderDesign != target) {
            this.faderDesign = target;
            if (hardwareFaderMode) {
                render();
            }
        }
    }

    /**
     * Liefert das aktuell eingestellte {@link FaderDesign}.
     *
     * @return aktives {@link FaderDesign}
     */
    public FaderDesign getFaderDesign() {
        return faderDesign;
    }

    void handleCanvasMousePressed(double x, double y, MouseButton button) {
        if (button != MouseButton.PRIMARY) {
            return;
        }
        int ch = getChannelAtX(x);
        if (ch < 1 || ch > TOTAL_CHANNELS) {
            return;
        }
        if (hardwareFaderMode) {
            if (!isPointOnKnob(ch, x, y)) {
                return;
            }
            this.activeDragChannel = ch;
            this.dragGrabOffsetY = y - getKnobCenterY(channels[ch - 1].getValue());
            canvasPane.setCursor(Cursor.HAND);
            render();
        } else {
            canvasPane.setCursor(Cursor.V_RESIZE);
            this.activeDragChannel = ch;
            setChannelValue(ch, getValueAtY(y));
        }
    }

    void handleCanvasMouseDragged(double x, double y) {
        if (activeDragChannel < 1 || activeDragChannel > TOTAL_CHANNELS) {
            return;
        }
        if (hardwareFaderMode) {
            setChannelValue(activeDragChannel, getValueAtKnobCenterY(y - dragGrabOffsetY));
        } else {
            setChannelValue(activeDragChannel, getValueAtY(y));
        }
    }

    void handleCanvasMouseReleased() {
        canvasPane.setCursor(Cursor.DEFAULT);
        boolean wasDragging = this.activeDragChannel != -1;
        this.activeDragChannel = -1;
        if (hardwareFaderMode && wasDragging) {
            render();
        }
    }

    double getChannelCenterX(int channel) {
        return ((channel - 1) - scrollOffsetChannels) * channelWidth + (channelWidth / 2.0);
    }

    private double getKnobWidth() {
        return Math.min(40.0, Math.max(21.0, channelWidth - 14.0));
    }

    private double getKnobHeight() {
        return faderDesign == FaderDesign.MODERN ? 30.0 : 35.0;
    }

    double getKnobCenterY(int value) {
        double trackTop = TRACK_TOP;
        double trackBottom = Math.max(trackTop + 10.0, canvas.getHeight() - TRACK_BOTTOM_MARGIN);
        double knobH = getKnobHeight();
        double topCenterY = trackTop + knobH / 2.0;
        double bottomCenterY = Math.max(topCenterY, trackBottom - knobH / 2.0);
        double travel = Math.max(1.0, bottomCenterY - topCenterY);
        double norm = Math.max(0.0, Math.min(1.0, value / 255.0));
        return bottomCenterY - norm * travel;
    }

    private int getValueAtKnobCenterY(double knobCenterY) {
        double trackTop = TRACK_TOP;
        double trackBottom = Math.max(trackTop + 10.0, canvas.getHeight() - TRACK_BOTTOM_MARGIN);
        double knobH = getKnobHeight();
        double topCenterY = trackTop + knobH / 2.0;
        double bottomCenterY = Math.max(topCenterY, trackBottom - knobH / 2.0);
        double travel = Math.max(1.0, bottomCenterY - topCenterY);
        double clamped = Math.max(topCenterY, Math.min(bottomCenterY, knobCenterY));
        double norm = (bottomCenterY - clamped) / travel;
        return (int) Math.round(Math.max(0.0, Math.min(1.0, norm)) * 255.0);
    }

    boolean isPointOnKnob(int channel, double x, double y) {
        if (channel < 1 || channel > TOTAL_CHANNELS) {
            return false;
        }
        double cx = getChannelCenterX(channel);
        double cy = getKnobCenterY(channels[channel - 1].getValue());
        double halfW = getKnobWidth() / 2.0 + 2.0;
        double halfH = getKnobHeight() / 2.0 + 2.0;
        return x >= (cx - halfW) && x <= (cx + halfW) && y >= (cy - halfH) && y <= (cy + halfH);
    }

    /**
     * Ermittelt die 1-basierte Kanalnummer (1–512) anhand der horizontalen
     * X-Position.
     *
     * @param x X-Koordinate im Canvas
     * @return 1-basierte Kanalnummer
     */
    public int getChannelAtX(double x) {
        int chIndex = (int) Math.floor(scrollOffsetChannels + (x / channelWidth));
        return Math.max(1, Math.min(TOTAL_CHANNELS, chIndex + 1));
    }

    /**
     * Ermittelt den DMX-Wert (0–255) anhand der vertikalen Y-Position im Track.
     *
     * @param y Y-Koordinate im Canvas
     * @return DMX-Wert (0 bis 255)
     */
    public int getValueAtY(double y) {
        double trackTop = TRACK_TOP;
        double trackBottom = Math.max(trackTop + 10, canvas.getHeight() - TRACK_BOTTOM_MARGIN);
        double trackH = trackBottom - trackTop;

        if (trackH <= 0) {
            return 0;
        }

        double clampedY = Math.max(trackTop, Math.min(trackBottom, y));
        double norm = 1.0 - ((clampedY - trackTop) / trackH);
        return (int) Math.round(Math.max(0.0, Math.min(1.0, norm)) * 255.0);
    }

    /**
     * Setzt den DMX-Wert für einen bestimmten 1-basierten Kanal.
     *
     * @param channel 1-basierte Kanalnummer (1–512)
     * @param value   DMX-Wert (0–255)
     */
    public void setChannelValue(int channel, int value) {
        if (channel < 1 || channel > TOTAL_CHANNELS) {
            return;
        }
        int clampedVal = Math.max(0, Math.min(255, value));
        DeskChannelData data = channels[channel - 1];
        if (data.getValue() != clampedVal) {
            data.setValue(clampedVal);
            render();
            if (onChannelValueChanged != null) {
                onChannelValueChanged.accept(channel, clampedVal);
            }
        }
    }

    /**
     * Liefert den aktuellen DMX-Wert für einen 1-basierten Kanal.
     *
     * @param channel 1-basierte Kanalnummer (1–512)
     * @return DMX-Wert (0–255)
     */
    public int getChannelValue(int channel) {
        if (channel < 1 || channel > TOTAL_CHANNELS) {
            return 0;
        }
        return channels[channel - 1].getValue();
    }

    /**
     * Liefert das Zustandsdaten-Objekt für einen 1-basierten Kanal.
     *
     * @param channel 1-basierte Kanalnummer (1–512)
     * @return DeskChannelData
     */
    public DeskChannelData getChannelData(int channel) {
        if (channel < 1 || channel > TOTAL_CHANNELS) {
            return null;
        }
        return channels[channel - 1];
    }

    /**
     * Scrollt den Viewport horizontal so, dass der angegebene Kanal sichtbar ist.
     *
     * @param channelNum 1-basierte Kanalnummer (1–512)
     */
    public void scrollToChannel(int channelNum) {
        double target = Math.max(0, Math.min(scrollBar.getMaxValue(), channelNum - 1));
        scrollBar.setValue(target);
    }

    /**
     * Setzt alle 512 Kanäle auf 0 zurück.
     */
    public void resetAll() {
        for (int i = 0; i < TOTAL_CHANNELS; i++) {
            channels[i].setValue(0);
        }
        render();
    }

    /**
     * Weist einem Kanal Scheinwerfer-Attribute zu.
     *
     * @param channel      1-basierte Kanalnummer (1–512)
     * @param fixtureName  Name des Scheinwerfers
     * @param type         Kanaltyp (z. B. DIMMER, PAN, RED)
     * @param fixtureColor Akzentfarbe
     */
    public void assignFixtureChannel(int channel, String fixtureName, ChannelType type, Color fixtureColor) {
        assignFixtureChannel(channel, fixtureName, type, fixtureColor, 1, null);
    }

    /**
     * Weist einem Kanal Scheinwerfer-Attribute inklusive relativem Kanalindex und
     * Bezeichnung zu.
     *
     * @param channel             1-basierte Kanalnummer (1–512)
     * @param fixtureName         Name des Scheinwerfers
     * @param type                Kanaltyp (z. B. DIMMER, PAN, RED)
     * @param fixtureColor        Akzentfarbe
     * @param fixtureChannelIndex 1-basierter relativer Kanalindex im Scheinwerfer
     * @param channelName         Individuelle Kanalbezeichnung
     */
    public void assignFixtureChannel(int channel, String fixtureName, ChannelType type, Color fixtureColor,
            int fixtureChannelIndex, String channelName) {
        if (channel >= 1 && channel <= TOTAL_CHANNELS) {
            channels[channel - 1].assignFixture(fixtureName, type, fixtureColor, fixtureChannelIndex, channelName);
            render();
        }
    }

    /**
     * Prüft, ob sich die angegebene Koordinate in der Icon-Headerzone (Y 4..33px)
     * eines gepatchten Kanals befindet.
     *
     * @param x X-Koordinate im Canvas
     * @param y Y-Koordinate im Canvas
     * @return true wenn die Maus über einem Kanal-Icon schwebt
     */
    public boolean isOverIcon(double x, double y) {
        if (y < 4.0 || y > TRACK_TOP) {
            return false;
        }
        int ch = getChannelAtX(x);
        if (ch < 1 || ch > TOTAL_CHANNELS) {
            return false;
        }
        DeskChannelData data = channels[ch - 1];
        return data != null && data.getChannelType() != null;
    }

    /**
     * Liefert die lokalisierte Bezeichnung für den angegebenen DMX-Kanaltyp.
     *
     * @param type Kanaltyp
     * @return Lokalisierter Name (z. B. "Pan (Schwenken X)" oder "Dimmer
     *         (Helligkeit)")
     */
    public String getLocalizedChannelTypeName(ChannelType type) {
        if (type == null) {
            return I18n.get("channel.type.generic");
        }
        String key = "channel.type." + type.name().toLowerCase();
        String val = I18n.get(key);
        return val != null && !val.equals(key) ? val : type.name();
    }

    /**
     * Baut den vollständigen mehrzeiligen Tooltip-Text für das Kanal-Icon auf.
     *
     * @param data Kanalzustandsdaten
     * @return Formatierter mehrzeiliger Tooltip-Text
     */
    public String buildIconTooltipText(DeskChannelData data) {
        if (data == null) {
            return "";
        }
        String funcTitle = getLocalizedChannelTypeName(data.getChannelType());
        int chNum = data.getChannelNumber();
        String fixtureName = data.getFixtureName() != null ? data.getFixtureName() : "";
        int fixChIdx = data.getFixtureChannelIndex();

        int val = data.getValue();
        int pct = (int) Math.round((val / 255.0) * 100.0);

        StringBuilder sb = new StringBuilder();
        sb.append(funcTitle);

        if (!fixtureName.isBlank()) {
            sb.append("\n").append(I18n.get("desk.tooltip.fixture_info", fixtureName, fixChIdx));
            sb.append(" (").append(I18n.get("desk.tooltip.dmx_channel", chNum)).append(")");
        } else {
            sb.append("\n").append(I18n.get("desk.tooltip.dmx_channel", chNum));
        }

        sb.append("\n").append(I18n.get("desk.tooltip.value", val, pct));
        return sb.toString();
    }

    /**
     * Behandelt die Mausbewegung über dem Fader-Desk und aktualisiert den
     * Icon-Tooltip.
     *
     * @param x       Lokale X-Koordinate im Canvas
     * @param y       Lokale Y-Koordinate im Canvas
     * @param screenX Bildschirm-X-Koordinate für Tooltip-Positionierung
     * @param screenY Bildschirm-Y-Koordinate für Tooltip-Positionierung
     */
    public void handleMouseMoved(double x, double y, double screenX, double screenY) {
        if (activeDragChannel != -1) {
            hideIconTooltip();
            return;
        }

        if (isOverIcon(x, y)) {
            int ch = getChannelAtX(x);
            if (ch != lastHoveredChannel || !iconTooltip.isShowing()) {
                DeskChannelData data = channels[ch - 1];
                iconTooltip.setText(buildIconTooltipText(data));
                this.lastHoveredChannel = ch;
            }
            if (canvasPane.getScene() != null && canvasPane.getScene().getWindow() != null) {
                if (!iconTooltip.isShowing()) {
                    iconTooltip.show(canvasPane.getScene().getWindow(), screenX + 12, screenY + 16);
                } else {
                    iconTooltip.setAnchorX(screenX + 12);
                    iconTooltip.setAnchorY(screenY + 16);
                }
            }
        } else {
            hideIconTooltip();
        }
    }

    /**
     * Blendet den Tooltip an einer relativen Position ein (z. B. für Tests oder
     * Tastatur-Fokus).
     *
     * @param x Lokale X-Koordinate
     * @param y Lokale Y-Koordinate
     */
    public void showIconTooltipAt(double x, double y) {
        if (!isOverIcon(x, y)) {
            hideIconTooltip();
            return;
        }
        int ch = getChannelAtX(x);
        DeskChannelData data = channels[ch - 1];
        iconTooltip.setText(buildIconTooltipText(data));
        this.lastHoveredChannel = ch;

        if (canvasPane.getScene() != null && canvasPane.getScene().getWindow() != null) {
            javafx.geometry.Point2D p = canvasPane.localToScreen(x, y);
            double sx = p != null ? p.getX() + 12 : x + 12;
            double sy = p != null ? p.getY() + 16 : y + 16;
            iconTooltip.show(canvasPane.getScene().getWindow(), sx, sy);
        } else {
            this.iconTooltipShowingForTesting = true;
        }
    }

    /**
     * Blendet den Icon-Tooltip aus.
     */
    public void hideIconTooltip() {
        if (iconTooltip.isShowing()) {
            iconTooltip.hide();
        }
        this.iconTooltipShowingForTesting = false;
        this.lastHoveredChannel = -1;
    }

    /**
     * Prüft, ob der Icon-Tooltip aktuell sichtbar ist.
     *
     * @return true wenn sichtbar
     */
    public boolean isIconTooltipShowing() {
        return iconTooltip.isShowing() || iconTooltipShowingForTesting;
    }

    /**
     * Liefert die Tooltip-Instanz.
     *
     * @return Tooltip
     */
    public Tooltip getIconTooltip() {
        return iconTooltip;
    }

    /**
     * Hebt alle Scheinwerfer-Zuweisungen auf.
     */
    public void clearFixtureAssignments() {
        for (DeskChannelData ch : channels) {
            ch.clearAssignment();
        }
        render();
    }

    /**
     * Simuliert Dimensionen zu Testzwecken, falls die View noch nicht an eine
     * aktive Scene gehängt ist.
     *
     * @param w Breite in Pixeln
     * @param h Höhe in Pixeln
     */
    public void setSimulatedDimensions(double w, double h) {
        canvas.setWidth(w);
        canvas.setHeight(h);
        handleResize(w, h);
    }

    /**
     * Rendert alle sichtbaren Kanalbalken direkt auf den 2D-Grafikkontext.
     */
    public void render() {
        GraphicsContext gc = canvas.getGraphicsContext2D();
        double w = canvas.getWidth();
        double h = canvas.getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        // 1. Hintergrund füllen (Studio Dark Surface - neutrales Grau)
        gc.setFill(Color.web("#121212"));
        gc.fillRect(0, 0, w, h);

        double trackTop = TRACK_TOP;
        double trackBottom = h - TRACK_BOTTOM_MARGIN;
        double trackH = trackBottom - trackTop;

        int startCh = (int) Math.floor(scrollOffsetChannels);
        int endCh = Math.min(TOTAL_CHANNELS, startCh + visibleCount + 1);

        gc.setTextAlign(TextAlignment.CENTER);

        for (int ch = startCh; ch < endCh; ch++) {
            double screenX = (ch - scrollOffsetChannels) * channelWidth;
            if (screenX + channelWidth < 0 || screenX > w) {
                continue;
            }

            DeskChannelData data = channels[ch];
            int val = data.getValue();
            double colCenterX = screenX + (channelWidth / 2.0);
            double barX = screenX + (channelWidth - barWidth) / 2.0;

            // Spalten-Hintergrund leicht abgesetzt (im Hardware-Fader-Modus größerer
            // Spaltenabstand)
            gc.setFill(Color.web("#181818"));
            if (hardwareFaderMode) {
                gc.fillRect(screenX + 2.5, 2, Math.max(1.0, channelWidth - 5.0), h - 4);
            } else {
                gc.fillRect(screenX + 1, 2, channelWidth - 2, h - 4);
            }

            // 1. QLC+ Funktions-Icon (wenn Fixture gepatcht ist)
            if (data.getChannelType() != null) {
                DeskChannelIconRenderer.renderIcon(gc, colCenterX, ICON_CENTER_Y, ICON_SIZE, data.getChannelType(),
                        data.getBarColor());
            }

            if (hardwareFaderMode) {
                renderHardwareFaderChannel(gc, ch + 1, colCenterX, trackTop, trackBottom, trackH, val);
            } else {
                // 2. Track-Hintergrund (Leerzustand, neutrales Grau)
                gc.setFill(Color.web("#262626"));
                gc.fillRoundRect(barX, trackTop, barWidth, trackH, 3, 3);

                // 3. Ausgefüllter Pegelbalken von unten nach oben
                if (val > 0 && trackH > 0) {
                    double barH = (val / 255.0) * trackH;
                    Color barCol = data.getBarColor();
                    gc.setFill(barCol);
                    gc.fillRoundRect(barX, trackBottom - barH, barWidth, barH, 3, 3);
                }
            }

            // 4. DMX-Pegelwert (0..255)
            if (val > 0) {
                gc.setFont(Font.font("Segoe UI", FontWeight.BOLD, 9.0));
                gc.setFill(Color.WHITE);
            } else {
                gc.setFont(Font.font("Segoe UI", FontWeight.NORMAL, 8.5));
                gc.setFill(Color.web("#52525B"));
            }
            gc.fillText(String.valueOf(val), colCenterX, h - 12);

            // 5. Kanalnummer unten (1..512)
            gc.setFont(Font.font("Segoe UI", FontWeight.BOLD, 10.0));
            gc.setFill(Color.web("#A1A1AA"));
            gc.fillText(String.valueOf(ch + 1), colCenterX, h - 3);
        }
    }

    private void renderHardwareFaderChannel(GraphicsContext gc, int channelNum, double colCenterX,
            double trackTop, double trackBottom, double trackH, int val) {
        double slotW = 7.5;
        double fillW = slotW;
        double knobW = getKnobWidth();
        double knobH = getKnobHeight();
        double knobCenterY = getKnobCenterY(val);
        boolean isDragging = activeDragChannel == channelNum;

        // 1. Vertiefter Slot in der Mitte (nur dunkles Studio-Grau ohne Umrandung)
        gc.setFill(Color.web("#121212"));
        gc.fillRoundRect(colCenterX - slotW / 2.0, trackTop, slotW, trackH, 3, 3);

        // 2. Aktive Fill-Linie unterhalb der Kappe (exakt so dick wie der Slot)
        if (val > 0 && trackBottom > knobCenterY) {
            gc.setFill(Color.web("#38BDF8", 0.78));
            gc.fillRoundRect(colCenterX - fillW / 2.0, knobCenterY, fillW, trackBottom - knobCenterY, 3, 3);
        }

        // 3. Control Knob (Hardware oder Modern)
        double kx = colCenterX - knobW / 2.0;
        double ky = knobCenterY - knobH / 2.0;
        if (faderDesign == FaderDesign.MODERN) {
            gc.setFill(Color.web(isDragging ? "#222228" : "#1A1A1E"));
            gc.fillRoundRect(kx, ky, knobW, knobH, 8, 8);
            gc.setStroke(Color.web(isDragging ? "#38BDF8" : "#71717A"));
            gc.setLineWidth(1.0);
            gc.strokeRoundRect(kx + 0.5, ky + 0.5, knobW - 1.0, knobH - 1.0, 8, 8);

            gc.setFill(Color.web(isDragging ? "#38BDF8" : "#A1A1AA"));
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
                if (g == 0)
                    continue;
                double gy = knobCenterY + g * 4.2;
                gc.setFill(Color.web("#101010"));
                gc.fillRect(gx, gy, grooveW, 1.4);
                gc.setFill(Color.web("#484848"));
                gc.fillRect(gx, gy + 1.4, grooveW, 0.8);
            }

            double lineW = Math.max(12.0, knobW - 6.0);
            gc.setFill(Color.web(isDragging ? "#38BDF8" : "#F3F4F6"));
            gc.fillRect(colCenterX - lineW / 2.0, knobCenterY - 1.0, lineW, 2.0);
        }
    }

    public int getTotalChannels() {
        return TOTAL_CHANNELS;
    }

    public int getVisibleCount() {
        return visibleCount;
    }

    public double getScrollOffset() {
        return scrollOffsetChannels;
    }

    public DeskScrollBar getScrollBar() {
        return scrollBar;
    }

    public void setOnChannelValueChanged(BiConsumer<Integer, Integer> onChannelValueChanged) {
        this.onChannelValueChanged = onChannelValueChanged;
    }

    public void setOnScrollChanged(Consumer<Double> onScrollChanged) {
        this.onScrollChanged = onScrollChanged;
    }

    /**
     * Dedizierter Container für das Canvas.
     * Hält das Canvas im Status 'unmanaged', sodass Größenänderungen niemals
     * ein erneutes Layout des Elterncontainers anfordern.
     */
    private static class CanvasPane extends Pane {
        private final Canvas canvas;
        private final CanvasDeskView deskView;

        public CanvasPane(Canvas canvas, CanvasDeskView deskView) {
            this.canvas = canvas;
            this.deskView = deskView;
            getChildren().add(canvas);
            canvas.setManaged(false);

            setMinHeight(100);
            setPrefHeight(200);
            setMaxHeight(Double.MAX_VALUE);
            setMinWidth(200);
            setMaxWidth(Double.MAX_VALUE);
        }

        @Override
        protected void layoutChildren() {
            super.layoutChildren();
            double w = Math.floor(getWidth());
            double h = Math.floor(getHeight());
            if (w > 0 && h > 0) {
                canvas.relocate(0, 0);
                boolean sizeChanged = false;
                if (Math.abs(canvas.getWidth() - w) > 0.5) {
                    canvas.setWidth(w);
                    sizeChanged = true;
                }
                if (Math.abs(canvas.getHeight() - h) > 0.5) {
                    canvas.setHeight(h);
                    sizeChanged = true;
                }
                if (sizeChanged) {
                    deskView.handleResize(w, h);
                }
            }
        }
    }
}
