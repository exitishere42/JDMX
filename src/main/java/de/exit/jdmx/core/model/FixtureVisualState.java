package de.exit.jdmx.core.model;

import javafx.scene.paint.Color;

import java.util.Objects;

/**
 * Unveränderliches Datenmodell für den aus dem aktuellen DMX-Universums-Zustand
 * berechneten visuellen Zustand eines Scheinwerfers.
 *
 * @param dimmer   Effektive Helligkeit im Bereich {@code 0.0} bis {@code 1.0}
 * @param color    Effektive Lichtfarbe (niemals {@code null})
 * @param strobing {@code true}, wenn ein Strobe-Effekt aktiv ist
 * @param pan      Normierte Pan-Position ({@code 0.0} bis {@code 1.0}, Standard {@code 0.5})
 * @param tilt     Normierte Tilt-Position ({@code 0.0} bis {@code 1.0}, Standard {@code 0.5})
 */
public record FixtureVisualState(
        double dimmer,
        Color color,
        boolean strobing,
        double pan,
        double tilt
) {
    /**
     * Kompakter Konstruktor mit Bereichsprüfung und Null-Sicherheit.
     */
    public FixtureVisualState {
        dimmer = Math.clamp(dimmer, 0.0, 1.0);
        color = Objects.requireNonNullElse(color, Color.WHITE);
        pan = Math.clamp(pan, 0.0, 1.0);
        tilt = Math.clamp(tilt, 0.0, 1.0);
    }

    /**
     * Erstellt einen ausgeschalteten Standardzustand (Blackout, Weiß, zentriert).
     *
     * @return Ausgeschalteter {@link FixtureVisualState}
     */
    public static FixtureVisualState off() {
        return new FixtureVisualState(0.0, Color.WHITE, false, 0.5, 0.5);
    }
}
