package de.exit.jdmx.core.project.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * DTO zur persistenten Speicherung des gesamten Show-Timeline-Tabs (*.jdmx).
 * Enthält alle importierten Songs, den aktiven Song, das Snapping-Raster sowie sämtliche Spuren und Clips.
 *
 * @param importedSongPaths Liste der absoluten Dateipfade aller importierten Audio-Songs
 * @param activeSongPath    Pfad des zuletzt aktiven Songs oder {@code null}
 * @param gridSnap          Name der aktiven Raster-Auflösung (z. B. "SEC_1")
 * @param tracks            Liste aller konfigurierten Spuren und Clips in Anzeigereihenfolge
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TimelineDataDto(
        List<String> importedSongPaths,
        String activeSongPath,
        String gridSnap,
        List<TimelineTrackDto> tracks
) {
    /**
     * Erzeugt einen leeren Standardzustand für die Show-Timeline.
     *
     * @return leeres {@link TimelineDataDto}
     */
    public static TimelineDataDto empty() {
        return new TimelineDataDto(List.of(), null, "SEC_1", List.of());
    }
}
