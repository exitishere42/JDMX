package de.exit.jdmx.core.project.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.List;

/**
 * Persistentes Datenmodell für ein JDMX-Projekt (*.jdmx).
 * Speichert Metadaten, Universums-Routings, gepatchte Fixtures mitsamt Koordinaten, Gerätegruppen, Lichtszenen sowie Chaser.
 *
 * @param version     Formatversion der Projektdatei (z. B. "1.0")
 * @param projectName Name des Projekts
 * @param savedAt     Zeitstempel der letzten Speicherung im ISO-8601-Format
 * @param universes   Liste der konfigurierten DMX-Universen
 * @param fixtures    Liste der gepatchten Fixtures mit Positionen
 * @param groups      Liste der konfigurierten Gerätegruppen
 * @param scenes        Liste der gespeicherten Lichtszenen (Cues)
 * @param chasers       Liste der konfigurierten Chaser (Sequenzen)
 * @param settings      Profileinstellungen (Sprache, Fullscreen, AutoSave, Shortcuts)
 * @param matrixButtons Liste der konfigurierten Buttons in der Button Matrix
 * @param timeline      Zustand der Show-Timeline (Songs, Tracks, Szenen-Clips, Raster)
 * @param masterBpm     Globales Master-Tempo in BPM (optional, Standard 120)
 * @param sound2Light   Einstellungen der Sound2Light-Engine (Audioquelle und Locks, optional)
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProjectData(
        String version,
        String projectName,
        String savedAt,
        List<UniverseDataDto> universes,
        List<FixtureDataDto> fixtures,
        List<GroupDataDto> groups,
        List<SceneDataDto> scenes,
        List<ChaserDataDto> chasers,
        SettingsDataDto settings,
        List<MatrixButtonDataDto> matrixButtons,
        TimelineDataDto timeline,
        Integer masterBpm,
        Sound2LightDataDto sound2Light
) {
    /**
     * Aktuelle Formatversion für neue Projektdateien.
     */
    public static final String CURRENT_VERSION = "1.0";

    /**
     * Überladener Konstruktor für Abwärtskompatibilität (ohne explizite Sound2Light-Einstellungen).
     */
    public ProjectData(String version, String projectName, String savedAt, List<UniverseDataDto> universes, List<FixtureDataDto> fixtures, List<GroupDataDto> groups, List<SceneDataDto> scenes, List<ChaserDataDto> chasers, SettingsDataDto settings, List<MatrixButtonDataDto> matrixButtons, TimelineDataDto timeline, Integer masterBpm) {
        this(version, projectName, savedAt, universes, fixtures, groups, scenes, chasers, settings, matrixButtons, timeline, masterBpm, null);
    }

    /**
     * Überladener Konstruktor für Abwärtskompatibilität (ohne explizites Master-Tempo).
     */
    public ProjectData(String version, String projectName, String savedAt, List<UniverseDataDto> universes, List<FixtureDataDto> fixtures, List<GroupDataDto> groups, List<SceneDataDto> scenes, List<ChaserDataDto> chasers, SettingsDataDto settings, List<MatrixButtonDataDto> matrixButtons, TimelineDataDto timeline) {
        this(version, projectName, savedAt, universes, fixtures, groups, scenes, chasers, settings, matrixButtons, timeline, null);
    }

    /**
     * Überladener Konstruktor für Abwärtskompatibilität (ohne explizite Timeline-Daten).
     */
    public ProjectData(String version, String projectName, String savedAt, List<UniverseDataDto> universes, List<FixtureDataDto> fixtures, List<GroupDataDto> groups, List<SceneDataDto> scenes, List<ChaserDataDto> chasers, SettingsDataDto settings, List<MatrixButtonDataDto> matrixButtons) {
        this(version, projectName, savedAt, universes, fixtures, groups, scenes, chasers, settings, matrixButtons, TimelineDataDto.empty(), null);
    }

    /**
     * Überladener Konstruktor für Abwärtskompatibilität (ohne explizite Matrix-Buttons).
     */
    public ProjectData(String version, String projectName, String savedAt, List<UniverseDataDto> universes, List<FixtureDataDto> fixtures, List<GroupDataDto> groups, List<SceneDataDto> scenes, List<ChaserDataDto> chasers, SettingsDataDto settings) {
        this(version, projectName, savedAt, universes, fixtures, groups, scenes, chasers, settings, List.of(), TimelineDataDto.empty());
    }

    /**
     * Überladener Konstruktor für Abwärtskompatibilität (ohne explizite Einstellungen).
     */
    public ProjectData(String version, String projectName, String savedAt, List<UniverseDataDto> universes, List<FixtureDataDto> fixtures, List<GroupDataDto> groups, List<SceneDataDto> scenes, List<ChaserDataDto> chasers) {
        this(version, projectName, savedAt, universes, fixtures, groups, scenes, chasers, SettingsDataDto.defaultSettings(), List.of(), TimelineDataDto.empty());
    }

    /**
     * Überladener Konstruktor für Abwärtskompatibilität (ohne explizite Szenen und Chaser).
     */
    public ProjectData(String version, String projectName, String savedAt, List<UniverseDataDto> universes, List<FixtureDataDto> fixtures, List<GroupDataDto> groups) {
        this(version, projectName, savedAt, universes, fixtures, groups, List.of(), List.of(), SettingsDataDto.defaultSettings(), List.of(), TimelineDataDto.empty());
    }

    /**
     * Überladener Konstruktor für Abwärtskompatibilität (ohne explizite Gruppen, Szenen und Chaser).
     */
    public ProjectData(String version, String projectName, String savedAt, List<UniverseDataDto> universes, List<FixtureDataDto> fixtures) {
        this(version, projectName, savedAt, universes, fixtures, List.of(), List.of(), List.of(), SettingsDataDto.defaultSettings(), List.of(), TimelineDataDto.empty());
    }

    /**
     * Erstellt ein leeres Projekt mit Vorgabewerten.
     *
     * @param name Name des neuen Projekts
     * @return Neue leere Instanz von {@link ProjectData}
     */
    public static ProjectData createEmpty(String name) {
        return new ProjectData(
                CURRENT_VERSION,
                name != null && !name.isBlank() ? name : "Default Project",
                Instant.now().toString(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                SettingsDataDto.defaultSettings(),
                List.of(),
                TimelineDataDto.empty(),
                120
        );
    }
}
