package de.exit.jdmx.core.project.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * DTO zur persistenten Speicherung einer einzelnen Spur (Track) bzw. eines Clips
 * in der Show-Timeline (*.jdmx).
 *
 * @param id          Eindeutige Track-ID
 * @param name        Anzeigename der Spur
 * @param muted       Ob die Spur stummgeschaltet ist
 * @param solo        Ob die Spur solo geschaltet ist
 * @param height      Spurhöhe in Pixeln
 * @param startTimeMs Startzeitpunkt des Clips in Millisekunden
 * @param durationMs  Dauer des Clips in Millisekunden
 * @param songName    Dateiname des zugewiesenen Songs oder {@code null}
 * @param songPath    Absoluter Pfad zur Audio-Datei oder {@code null}
 * @param sceneId     ID der zugewiesenen Lichtszene oder {@code null}
 * @param sceneName   Name der zugewiesenen Lichtszene oder {@code null}
 * @param colorHex    Benutzerdefinierte Clip-Farbe als Hex-Code oder {@code null}
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TimelineTrackDto(
        String id,
        String name,
        boolean muted,
        boolean solo,
        double height,
        long startTimeMs,
        long durationMs,
        String songName,
        String songPath,
        String sceneId,
        String sceneName,
        String colorHex
) {
}
