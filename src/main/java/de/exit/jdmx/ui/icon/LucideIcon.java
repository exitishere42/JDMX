package de.exit.jdmx.ui.icon;

import javafx.geometry.Pos;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

/**
 * Standardkonforme Vektor-Icons aus dem Lucide Icon Set (lucide.dev) basierend auf JavaFX {@link SVGPath}.
 * <p>
 * Verwendet die exakten mathematischen SVG-Pfade von Lucide.
 * Strikte Einhaltung der Zero-Emoji-Regel. Unterstützt stufenlose Farb- und Größenanpassung.
 * </p>
 */
public class LucideIcon extends StackPane {

    /** Der primäre SVG-Pfad des Icons. */
    private final SVGPath svgPath;

    /** Name des aktuellen Lucide-Icons. */
    private String name;

    /** Gewünschte Pixelgröße (Breite und Höhe). */
    private final double size;

    /**
     * Erstellt ein neues Lucide-Vektor-Icon auf Basis von SVGPath.
     *
     * @param name  Name des Icons (z. B. "power", "square", "sliders", "box")
     * @param size  Größe in Pixeln
     * @param color Vektor-Farbe
     */
    public LucideIcon(String name, double size, Color color) {
        this.name = name != null ? name.toLowerCase() : "circle";
        this.size = size;

        setAlignment(Pos.CENTER);
        setMinSize(size, size);
        setPrefSize(size, size);
        setMaxSize(size, size);

        this.svgPath = new SVGPath();
        svgPath.setStrokeLineCap(StrokeLineCap.ROUND);
        svgPath.setStrokeLineJoin(StrokeLineJoin.ROUND);

        updateSvg(color);
        getChildren().add(svgPath);
    }

    /**
     * Ändert die Farbe des Icons.
     *
     * @param color Neue Farbe
     */
    public void setColor(Color color) {
        if (isFilledIcon(name)) {
            svgPath.setFill(color);
            svgPath.setStroke(color);
        } else {
            svgPath.setFill(Color.TRANSPARENT);
            svgPath.setStroke(color);
        }
    }

    /**
     * Liefert die aktuelle Farbe des Icons.
     *
     * @return die {@link Color} des Vektor-Pfads
     */
    public Color getColor() {
        return (Color) svgPath.getStroke();
    }

    /**
     * Ändert Icon-Name und Farbe.
     *
     * @param name  Neuer Icon-Name
     * @param color Neue Farbe
     */
    public void setIcon(String name, Color color) {
        this.name = name != null ? name.toLowerCase() : "circle";
        updateSvg(color);
    }

    /**
     * Liefert den aktuellen Icon-Namen.
     *
     * @return Icon-Name
     */
    public String getName() {
        return name;
    }

    /**
     * Liefert die konfigurierte Pixelgröße des Icons.
     *
     * @return Icon-Größe in Pixeln
     */
    public double getSize() {
        return size;
    }

    /**
     * Liefert den internen {@link SVGPath} des Icons.
     *
     * @return SVGPath Instanz
     */
    public SVGPath getSvgPath() {
        return svgPath;
    }

    /**
     * Aktualisiert den SVG-Pfad und die Skalierung entsprechend des Icon-Namens.
     */
    private void updateSvg(Color color) {
        String pathData = getSvgPathData(name);
        svgPath.setContent(pathData);

        double scale = size / 24.0;
        svgPath.setScaleX(scale);
        svgPath.setScaleY(scale);
        svgPath.setStrokeWidth(2.0);

        if (isFilledIcon(name)) {
            svgPath.setFill(color);
            svgPath.setStroke(color);
        } else {
            svgPath.setFill(Color.TRANSPARENT);
            svgPath.setStroke(color);
        }
    }

    /**
     * Prüft, ob ein Icon standardmäßig solide gefüllt sein soll.
     */
    private boolean isFilledIcon(String iconName) {
        return "square".equals(iconName) || "stop".equals(iconName) || "play".equals(iconName) || "pause".equals(iconName);
    }

    /**
     * Liefert die exakten Lucide SVG Path Data Strings (24x24 ViewBox).
     *
     * @param iconName Name des Lucide-Icons
     * @return SVG-Pfad-Daten
     */
    public static String getSvgPathData(String iconName) {
        return switch (iconName) {
            case "power" ->
                // Lucide power: circle arc + vertical line
                "M12 2v10 M18.36 6.64a9 9 0 1 1-12.73 0";
            case "square", "stop" ->
                // Lucide square
                "M3 5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z";
            case "play" ->
                // Lucide play
                "M6 4l15 8-15 8z";
            case "pause" ->
                // Lucide pause: two solid vertical bars
                "M6 4h4v16H6z M14 4h4v16h-4z";
            case "box", "stage" ->
                // Lucide box / isometric stage
                "M21 8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16Z " +
                "M3.27 6.96 12 12.01l8.73-5.05 M12 22.08V12";
            case "sliders" ->
                // Lucide sliders
                "M4 21v-7 M4 10V3 M12 21v-9 M12 8V3 M20 21v-5 M20 12V3 M1 14h6 M9 8h6 M17 16h6";
            case "grid", "layout-grid" ->
                // Lucide layout-grid
                "M3 3h7v7H3z M14 3h7v7h-7z M14 14h7v7h-7z M3 14h7v7H3z";
            case "audio-lines", "music" ->
                // Lucide audio-lines
                "M2 10v3 M6 6v11 M10 3v18 M14 8v7 M18 5v13 M22 10v3";
            case "arrow-right-left", "arrows-horizontal", "io" ->
                // Lucide arrow-right-left
                "M16 3l4 4-4 4 M20 7H4 M8 21l-4-4 4-4 M4 17h16";
            case "arrow-left" ->
                // Lucide arrow-left
                "M19 12H5 M12 19l-7-7 7-7";
            case "arrow-up" ->
                // Lucide arrow-up
                "M12 19V5 M5 12l7-7 7 7";
            case "arrow-down" ->
                // Lucide arrow-down
                "M12 5v14 M19 12l-7 7-7-7";
            case "arrow-right" ->
                // Lucide arrow-right
                "M5 12h14 M12 5l7 7-7 7";
            case "arrow-right-to-line" ->
                // Lucide arrow-right-to-line
                "M17 12H3 M11 18l6-6-6-6 M21 5v14";
            case "arrow-left-to-line" ->
                // Lucide arrow-left-to-line
                "M3 5v14 M13 6l-6 6 6 6 M7 12h14";
            case "layers" ->
                // Lucide layers
                "m12.83 2.18a2 2 0 0 0-1.66 0L2.6 6.08a1 1 0 0 0 0 1.83l8.58 3.9a2 2 0 0 0 1.66 0l8.58-3.9a1 1 0 0 0 0-1.83Z M22 12.5l-8.58 3.9a2 2 0 0 1-1.66 0L2 12.5 M22 17.5l-8.58 3.9a2 2 0 0 1-1.66 0L2 17.5";
            case "list-music" ->
                // Lucide list-music
                "M21 15V6 M18.5 18a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5Z M12 12H3 M16 6H3 M12 18H3";
            case "sparkles" ->
                // Lucide sparkles
                "m12 3-1.9 5.8a2 2 0 0 1-1.3 1.3L3 12l5.8 1.9a2 2 0 0 1 1.3 1.3L12 21l1.9-5.8a2 2 0 0 1 1.3-1.3L21 12l-5.8-1.9a2 2 0 0 1-1.3-1.3Z M5 3v4 M19 17v4 M3 5h4 M17 19h4";
            case "cable", "network" ->
                // Lucide cable
                "M4 12v6 M16 12v6 M8 12v2 M12 12v2 M3 18h18 M18 6h-4a2 2 0 0 0-2 2v4 M6 6h4a2 2 0 0 1 2 2v4";
            case "usb" ->
                // Offizielles Lucide USB Vektor-Icon
                "M4.7 19.3L19 5 M21 3l-3 1 2 2Z M9.26 7.68L5 12l2 5 M10 14l5 2 3.5-3.5 M18 12l1-1 1 1-1 1Z M10 8a1 1 0 1 0 0-2 1 1 0 0 0 0 2Z M4 21a1 1 0 1 0 0-2 1 1 0 0 0 0 2Z";
            case "cpu", "microchip" ->
                // Lucide cpu
                "M6 4h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z M9 9h6v6H9z M9 1v3 M15 1v3 M9 20v3 M15 20v3 M20 9h3 M20 14h3 M1 9h3 M1 14h3";
            case "activity", "traffic" ->
                // Lucide activity pulse
                "M22 12h-4l-3 9L9 3l-3 9H2";
            case "x" ->
                // Lucide x
                "M18 6 6 18 M6 6l12 12";
            case "plus" ->
                // Lucide plus
                "M5 12h14 M12 5v14";
            case "minus" ->
                // Lucide minus
                "M5 12h14";
            case "zoom-in" ->
                // Lucide zoom-in
                "M11 8v6 M8 11h6 M21 21l-4.35-4.35 M19 11a8 8 0 1 1-16 0 8 8 0 0 1 16 0Z";
            case "zoom-out" ->
                // Lucide zoom-out
                "M8 11h6 M21 21l-4.35-4.35 M19 11a8 8 0 1 1-16 0 8 8 0 0 1 16 0Z";
            case "lightbulb", "lamp" ->
                // Lucide lightbulb
                "M15 14c.2-1 .7-1.7 1.5-2.5 1-.9 1.5-2.2 1.5-3.5A6 6 0 0 0 6 8c0 1 .2 2.2 1.5 3.5.7.7 1.3 1.5 1.5 2.5 M9 18h6 M10 22h4";
            case "file-plus" ->
                // Lucide file-plus
                "M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z M14 2v4a2 2 0 0 0 2 2h4 M9 15h6 M12 12v6";
            case "folder-open" ->
                // Lucide folder-open
                "m6 14 1.5-2.9A2 2 0 0 1 9.24 10H20a2 2 0 0 1 1.94 2.5l-1.54 6a2 2 0 0 1-1.95 1.5H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h3.9a2 2 0 0 1 1.69.9l.81 1.2a2 2 0 0 0 1.67.9H18a2 2 0 0 1 2 2v2";
            case "save" ->
                // Lucide save
                "M15.2 3a2 2 0 0 1 1.4.6l3.8 3.8a2 2 0 0 1 .6 1.4V19a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z M17 21v-7a1 1 0 0 0-1-1H8a1 1 0 0 0-1 1v7 M7 3v4a1 1 0 0 0 1 1h7";
            case "file-pen", "save-as" ->
                // Lucide file-pen
                "M12 22h6a2 2 0 0 0 2-2V7l-5-5H6a2 2 0 0 0-2 2v10 M14 2v4a2 2 0 0 0 2 2h4 M10.4 12.6a2 2 0 1 1 3 3L8 21l-4 1 1-4Z";
            case "undo-2", "undo" ->
                // Lucide undo-2
                "M9 14 4 9l5-5 M4 9h10.5a5.5 5.5 0 0 1 5.5 5.5a5.5 5.5 0 0 1-5.5 5.5H11";
            case "redo-2", "redo" ->
                // Lucide redo-2
                "m15 14 5-5-5-5 M20 9H9.5A5.5 5.5 0 0 0 4 14.5A5.5 5.5 0 0 0 9.5 20H13";
            case "settings" ->
                // Lucide settings
                "M9.671 4.136a2.34 2.34 0 0 1 4.659 0 2.34 2.34 0 0 0 3.319 1.915 2.34 2.34 0 0 1 2.33 4.033 2.34 2.34 0 0 0 0 3.831 2.34 2.34 0 0 1-2.33 4.033 2.34 2.34 0 0 0-3.319 1.915 2.34 2.34 0 0 1-4.659 0 2.34 2.34 0 0 0-3.32-1.915 2.34 2.34 0 0 1-2.33-4.033 2.34 2.34 0 0 0 0-3.831A2.34 2.34 0 0 1 6.35 6.051a2.34 2.34 0 0 0 3.319-1.915 M12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6z";
            case "maximize", "fullscreen" ->
                // Lucide maximize
                "M8 3H5a2 2 0 0 0-2 2v3 M21 8V5a2 2 0 0 0-2-2h-3 M3 16v3a2 2 0 0 0 2 2h3 M16 21h3a2 2 0 0 0 2-2v-3";
            case "keyboard" ->
                // Lucide keyboard
                "M4 4h16a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z M6 8h.01 M10 8h.01 M14 8h.01 M18 8h.01 M8 12h.01 M12 12h.01 M16 12h.01 M7 16h10";
            case "rotate-ccw", "reset" ->
                // Lucide rotate-ccw
                "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8 M3 3v5h5";
            case "check" ->
                // Lucide check
                "M20 6 9 17l-5-5";
            case "bookmark" ->
                // Lucide bookmark
                "M19 21l-7-4-7 4V5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v16z";
            case "bookmark-check" ->
                // Lucide bookmark-check
                "M19 21l-7-4-7 4V5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v16z M9 10l2 2 4-4";
            case "copy" ->
                // Lucide copy
                "M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2 M10 8h10a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H10a2 2 0 0 1-2-2V10a2 2 0 0 1 2-2z";
            case "folder" ->
                // Lucide folder
                "M20 20a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.69-.9L9.6 3.9A2 2 0 0 0 7.93 3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2Z";
            case "star" ->
                // Lucide star
                "M12 2l3.09 6.26L22 9.27l-5 4.87 1.18 6.88L12 17.77l-6.18 3.25L7 14.14 2 9.27l6.91-1.01L12 2z";
            case "sun", "intensity" ->
                // Lucide sun
                "M12 2v2 M12 20v2 M4.93 4.93l1.41 1.41 M17.66 17.66l1.41 1.41 M2 12h2 M20 12h2 M6.34 17.66l-1.41 1.41 M19.07 4.93l-1.41 1.41 M12 7a5 5 0 1 0 0 10 5 5 0 0 0 0-10z";
            case "palette", "color" ->
                // Lucide palette
                "M12 2C6.5 2 2 6.5 2 12c0 3.6 2 5.5 4 5.5.9 0 1.5-.4 1.8-.8.3-.4.6-.7 1.2-.7H11a4 4 0 0 1 4 4v.5c0 1.9 1.6 3.5 3.5 3.5 3 0 5.5-3.8 5.5-7.5 0-5.5-4.5-10-10-10z";
            case "mouse-pointer-2", "mouse-pointer", "cursor" ->
                // Lucide mouse-pointer-2
                "M4.037 4.688a.495.495 0 0 1 .651-.651l16 6.5a.5.5 0 0 1-.063.947l-6.124 1.58a2 2 0 0 0-1.438 1.438l-1.58 6.124a.5.5 0 0 1-.947.063z";
            case "search", "find" ->
                // Lucide search
                "M11 19a8 8 0 1 0 0-16 8 8 0 0 0 0 16z M21 21l-4.35-4.35";
            case "tag" ->
                // Lucide tag
                "M12 2H2v10l9.29 9.29a2.41 2.41 0 0 0 3.42 0l6.58-6.58a2.41 2.41 0 0 0 0-3.42L12 2z M7 7h.01";
            case "grid-3x3" ->
                // Lucide grid-3x3
                "M3 5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z M3 9h18 M3 15h18 M9 3v18 M15 3v18";
            case "sun-dim" ->
                // Lucide sun-dim
                "M12 8a4 4 0 1 0 4 4a4 4 0 0 0-4-4z M12 2v2 M12 20v2 M2 12h2 M20 12h2 M4.93 4.93l1.41 1.41 M17.66 17.66l1.41 1.41 M6.34 17.66l-1.41 1.41 M19.07 4.93l-1.41 1.41";
            case "chevron-up" ->
                // Lucide chevron-up
                "m18 15-6-6-6 6";
            case "chevron-down" ->
                // Lucide chevron-down
                "m6 9 6 6 6-6";
            case "chevron-right" ->
                // Lucide chevron-right
                "m9 18 6-6-6-6";
            case "chevron-left" ->
                // Lucide chevron-left
                "m15 18-6-6 6-6";
            case "arrow-up-to-line" ->
                // Lucide arrow-up-to-line
                "M12 17V3 M6 9l6-6 6 6 M19 21H5";
            case "arrow-down-to-line" ->
                // Lucide arrow-down-to-line
                "M12 7v14 M6 15l6 6 6-6 M19 3H5";
            case "arrow-up-circle" ->
                // Lucide arrow-up-circle
                "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2z M12 16V8 M8 12l4-4 4 4";
            case "download" ->
                // Lucide download
                "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4 M7 10l5 5 5-5 M12 15V3";
            case "refresh-cw" ->
                // Lucide refresh-cw
                "M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8 M21 3v5h-5 M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16 M3 21v-5h5";
            case "crosshair", "move", "position" ->
                // Lucide crosshair
                "M12 2v4 M12 18v4 M2 12h4 M18 12h4 M12 6a6 6 0 1 0 0 12 6 6 0 0 0 0-12z";
            case "pencil", "edit" ->
                // Lucide pencil
                "M17 3a2.85 2.85 0 1 1 4 4L7.5 20.5 2 22l1.5-5.5Z M15 5l4 4";
            case "trash-2" ->
                // Lucide trash-2
                "M3 6h18 M19 6v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6 M8 6V4c0-1 1-2 2-2h4c1 0 2 1 2 2v2 M10 11v6 M14 11v6";
            case "trash", "delete" ->
                // Lucide trash
                "M3 6h18 M19 6v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6 M8 6V4c0-1 1-2 2-2h4c1 0 2 1 2 2v2";
            case "info" ->
                // Lucide info
                "M12 16v-4 M12 8h.01 M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2z";
            case "help-circle", "help", "question" ->
                // Lucide help-circle
                "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2z M9.09 9a3 3 0 0 1 5.83 1c0 2-3 3-3 3 M12 17h.01";
            case "toggle-left" ->
                // Lucide toggle-left
                "M8 6h8a6 6 0 0 1 0 12H8A6 6 0 0 1 8 6z M8 10a2 2 0 1 0 0 4 2 2 0 0 0 0-4z";
            case "toggle-right" ->
                // Lucide toggle-right
                "M8 6h8a6 6 0 0 1 0 12H8A6 6 0 0 1 8 6z M16 10a2 2 0 1 0 0 4 2 2 0 0 0 0-4z";
            case "alert-triangle", "alert", "warning" ->
                // Lucide alert-triangle
                "m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3Z M12 9v4 M12 17h.01";
            case "external-link" ->
                // Lucide external-link
                "M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6 M15 3h6v6 M10 14L21 3";
            case "user-minus" ->
                // Lucide user-minus
                "M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2 M9 7a4 4 0 1 0 0-8 4 4 0 0 0 0 8z M22 11h-6";
            case "user-plus" ->
                // Lucide user-plus
                "M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2 M9 7a4 4 0 1 0 0-8 4 4 0 0 0 0 8z M19 11v6 M22 14h-6";
            case "users" ->
                // Lucide users
                "M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2 M9 7a4 4 0 1 0 0-8 4 4 0 0 0 0 8z M22 21v-2a4 4 0 0 0-3-3.87 M16 3.13a4 4 0 0 1 0 7.75";
            case "zap", "flash" ->
                // Lucide zap
                "M4 14a1 1 0 0 1-.78-1.63l9.9-10.2a.5.5 0 0 1 .86.46l-1.92 6.02A1 1 0 0 0 13 10h7a1 1 0 0 1 .78 1.63l-9.9 10.2a.5.5 0 0 1-.86-.46l1.92-6.02A1 1 0 0 0 11 14z";
            case "gem", "diamond", "prism" ->
                // Lucide gem
                "M6 3h12l4 6-10 12L2 9z M11 3 8 9l4 12 4-12-3-6 M2 9h20";
            case "gauge", "speed" ->
                // Lucide gauge
                "m12 14 4-4 M3.34 19a10 10 0 1 1 17.32 0";
            case "disc", "gobo" ->
                // Lucide disc
                "M12 2a10 10 0 1 0 0 20a10 10 0 0 0 0-20z M12 10a2 2 0 1 0 0 4a2 2 0 0 0 0-4z";
            case "arrow-up-down", "tilt" ->
                // Lucide arrow-up-down
                "m21 16-4 4-4-4 M17 20V4 M3 8l4-4 4 4 M7 4v16";
            case "arrow-left-right", "pan" ->
                // Lucide arrow-left-right
                "M8 3 4 7l4 4 M4 7h16 M16 21l4-4-4-4 M20 17H4";
            case "wrench", "maintenance" ->
                // Lucide wrench
                "M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94l-3.76 3.76z";
            case "life-buoy", "support" ->
                // Lucide life-buoy
                "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2zm0 15a5 5 0 1 1 5-5 5 5 0 0 1-5 5zm3.5-3.5L19 17m-14 0l3.5-3.5m0-7L5 7m14 0l-3.5 3.5";
            case "message-square" ->
                // Lucide message-square
                "M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z";
            case "bug" ->
                // Lucide bug
                "m8 2 1.88 1.88 M14.12 3.88 16 2 M9 7.13v-1a3.003 3.003 0 1 1 6 0v1 M12 20c-3.3 0-6-2.7-6-6v-3a4 4 0 0 1 4-4h4a4 4 0 0 1 4 4v3c0 3.3-2.7 6-6 6 M12 20v-9 M6.53 9C4.6 8.8 3 7.1 3 5 M6 13H2 M3 21c0-2.1 1.7-3.9 3.8-4 M20.97 5c0 2.1-1.6 3.8-3.5 4 M22 13h-4 M17.2 17c2.1.1 3.8 1.9 3.8 4";
            case "send" ->
                // Lucide send
                "m22 2-7 20-4-9-9-4ZM22 2 11 13";
            case "flask", "flask-conical", "lab", "test-tube" ->
                // Lucide flask-conical
                "M10 2v7.31L4.75 20.5A2 2 0 0 0 6.5 23h11a2 2 0 0 0 1.75-2.5L14 9.31V2 M8.5 2h7 M14 9.3a6.5 6.5 0 0 0-4 0";
            case "circle" ->
                // Lucide circle
                "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2z";
            default ->
                // Lucide circle
                "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2z";
        };
    }
}
