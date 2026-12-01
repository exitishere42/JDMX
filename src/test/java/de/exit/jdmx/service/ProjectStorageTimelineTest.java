package de.exit.jdmx.service;

import de.exit.jdmx.core.model.TimelineGridSnap;
import de.exit.jdmx.core.model.TimelineTrack;
import de.exit.jdmx.core.project.model.ProjectData;
import de.exit.jdmx.core.project.model.SettingsDataDto;
import de.exit.jdmx.core.project.model.TimelineDataDto;
import de.exit.jdmx.core.project.model.TimelineTrackDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * TDD-Tests für die vollständige Persistenz des Show-Timeline-Tabs
 * ({@link TimelineDataDto}, {@link TimelineTrackDto}, {@link TimelineService} & {@link ProjectStorageService}).
 */
class ProjectStorageTimelineTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Sollte komplexe Timeline mit Songs, Szenen-Clips, Farben, Mute/Solo und Raster speichern und exakt wiederherstellen")
    void shouldSaveAndRestoreFullTimelineRoundtrip() throws IOException {
        File songFile1 = tempDir.resolve("showtanz26.mp3").toFile();
        Files.writeString(songFile1.toPath(), "dummy-audio-1");
        File songFile2 = tempDir.resolve("fanfare.wav").toFile();
        Files.writeString(songFile2.toPath(), "dummy-audio-2");

        TimelineService sourceService = new TimelineService();
        sourceService.importSong(songFile1);
        sourceService.importSong(songFile2);

        // Track 1 mit Song, Mute & verschobener Startzeit
        TimelineTrack audioTrack = sourceService.getTracks().get(0);
        sourceService.assignSongToTrack(audioTrack.getId(), songFile1);
        sourceService.setTrackStartTimeMs(audioTrack.getId(), 1500L);
        sourceService.setTrackMuted(audioTrack.getId(), true);

        // Track 2: Szenen-Clip mit individueller Farbe, Solo, Position & Dauer
        TimelineTrack sceneTrack = sourceService.addSceneTrack("scene-intro", "Intro Blau", 2000L, 8500L);
        sourceService.setTrackClipColor(sceneTrack.getId(), "#38BDF8");
        sourceService.setTrackSolo(sceneTrack.getId(), true);

        // Raster auf 1/2 Sekunde umstellen
        sourceService.setGridSnap(TimelineGridSnap.SEC_1_2);

        TimelineDataDto timelineDto = sourceService.toProjectDto();
        ProjectData project = new ProjectData(
                ProjectData.CURRENT_VERSION,
                "Show2026",
                "2026-12-01T22:00:00Z",
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                SettingsDataDto.defaultSettings(),
                List.of(),
                timelineDto
        );

        ProjectStorageService storage = new ProjectStorageService(tempDir.toFile());
        File projectFile = tempDir.resolve("show2026.jdmx").toFile();
        storage.saveProject(project, projectFile);

        // In frischen Service zurückladen
        ProjectData loadedProject = storage.loadProject(projectFile);
        assertThat(loadedProject.timeline()).isNotNull();

        TimelineService targetService = new TimelineService();
        targetService.restoreFromProject(loadedProject.timeline());

        // 1. Importierte Songs & aktiver Song
        assertThat(targetService.getImportedSongs()).containsExactly(songFile1, songFile2);
        assertThat(targetService.getActiveSongFile()).isEqualTo(songFile1);

        // 2. Raster-Einstellung
        assertThat(targetService.getGridSnap()).isEqualTo(TimelineGridSnap.SEC_1_2);

        // 3. Tracks & Clips
        assertThat(targetService.getTracks()).hasSize(2);

        TimelineTrack restoredAudio = targetService.getTracks().get(0);
        assertThat(restoredAudio.getId()).isEqualTo(audioTrack.getId());
        assertThat(restoredAudio.hasSong()).isTrue();
        assertThat(restoredAudio.getSongFile()).isEqualTo(songFile1);
        assertThat(restoredAudio.getSongName()).isEqualTo("showtanz26.mp3");
        assertThat(restoredAudio.getStartTimeMs()).isEqualTo(1500L);
        assertThat(restoredAudio.isMuted()).isTrue();
        assertThat(restoredAudio.isSolo()).isFalse();

        TimelineTrack restoredScene = targetService.getTracks().get(1);
        assertThat(restoredScene.getId()).isEqualTo(sceneTrack.getId());
        assertThat(restoredScene.hasScene()).isTrue();
        assertThat(restoredScene.getSceneId()).isEqualTo("scene-intro");
        assertThat(restoredScene.getSceneName()).isEqualTo("Intro Blau");
        assertThat(restoredScene.getStartTimeMs()).isEqualTo(2000L);
        assertThat(restoredScene.getDurationMs()).isEqualTo(8500L);
        assertThat(restoredScene.getColorHex()).isEqualTo("#38BDF8");
        assertThat(restoredScene.isSolo()).isTrue();
    }

    @Test
    @DisplayName("Sollte beim Zurücksetzen (resetTimeline) alle Songs, Clips und Spuren sauber leeren")
    void shouldResetTimelineCompletely() {
        TimelineService service = new TimelineService();
        File dummySong = tempDir.resolve("test.mp3").toFile();
        service.importSong(dummySong);
        service.assignSongToTrack(service.getTracks().get(0).getId(), dummySong);
        service.addSceneTrack("sc-1", "Strobe", 1000L, 4000L);
        service.setGridSnap(TimelineGridSnap.SEC_5);

        assertThat(service.getTracks()).hasSize(2);
        assertThat(service.getImportedSongs()).hasSize(1);

        service.resetTimeline();

        assertThat(service.getTracks()).hasSize(1);
        assertThat(service.getTracks().get(0).getName()).isEqualTo("Track 1");
        assertThat(service.getTracks().get(0).hasSong()).isFalse();
        assertThat(service.getTracks().get(0).hasScene()).isFalse();
        assertThat(service.getImportedSongs()).isEmpty();
        assertThat(service.getActiveSongFile()).isNull();
        assertThat(service.getGridSnap()).isEqualTo(TimelineGridSnap.SEC_1);
    }

    @Test
    @DisplayName("Sollte ältere Projektdateien ohne timeline-Block abwärtskompatibel und ohne Fehler laden")
    void shouldHandleLegacyProjectWithoutTimelineBlockGracefully() throws IOException {
        String legacyJson = """
                {
                  "version": "1.0",
                  "projectName": "LegacyShow",
                  "savedAt": "2026-11-10T12:00:00Z",
                  "universes": [],
                  "fixtures": [],
                  "groups": [],
                  "scenes": [],
                  "chasers": []
                }
                """;
        File legacyFile = tempDir.resolve("legacy.jdmx").toFile();
        Files.writeString(legacyFile.toPath(), legacyJson);

        ProjectStorageService storage = new ProjectStorageService(tempDir.toFile());
        ProjectData loaded = storage.loadProject(legacyFile);

        TimelineService service = new TimelineService();
        service.addSceneTrack("old-scene", "Old", 0L, 3000L);

        assertThatCode(() -> service.restoreFromProject(loaded.timeline())).doesNotThrowAnyException();
        assertThat(service.getTracks()).hasSize(1);
        assertThat(service.getTracks().get(0).hasScene()).isFalse();
    }

    @Test
    @DisplayName("Sollte nicht abstürzen, wenn eine gespeicherte Song-Datei auf der Festplatte fehlt")
    void shouldHandleMissingSongFileGracefullyOnRestore() {
        File missingFile = tempDir.resolve("deleted_song.mp3").toFile();
        TimelineDataDto dto = new TimelineDataDto(
                List.of(missingFile.getAbsolutePath()),
                missingFile.getAbsolutePath(),
                "SEC_1",
                List.of(new TimelineTrackDto(
                        "track-1",
                        "deleted_song.mp3",
                        false,
                        false,
                        TimelineTrack.DEFAULT_TRACK_HEIGHT,
                        0L,
                        120_000L,
                        "deleted_song.mp3",
                        missingFile.getAbsolutePath(),
                        null,
                        null,
                        null
                ))
        );

        TimelineService service = new TimelineService();
        assertThatCode(() -> service.restoreFromProject(dto)).doesNotThrowAnyException();

        assertThat(service.getTracks()).hasSize(1);
        assertThat(service.getTracks().get(0).getSongName()).isEqualTo("deleted_song.mp3");
        assertThat(service.getTracks().get(0).getDurationMs()).isEqualTo(120_000L);
    }
}
