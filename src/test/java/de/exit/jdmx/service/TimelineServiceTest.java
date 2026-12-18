package de.exit.jdmx.service;

import de.exit.jdmx.core.model.TimelineTrack;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit-Tests für den {@link TimelineService}.
 */
class TimelineServiceTest {

    @Test
    @DisplayName("Sollte standardmäßig mit Track 1 starten")
    void shouldStartWithDefaultTrackOne() {
        TimelineService service = new TimelineService();

        List<TimelineTrack> tracks = service.getTracks();
        assertThat(tracks).hasSize(1);
        assertThat(tracks.get(0).getName()).isEqualTo("Track 1");
        assertThat(tracks.get(0).isMuted()).isFalse();
    }

    @Test
    @DisplayName("Sollte neue Tracks mit fortlaufender Nummerierung hinzufügen")
    void shouldAddTracksSequentially() {
        TimelineService service = new TimelineService();

        TimelineTrack track2 = service.addTrack();
        assertThat(track2.getName()).isEqualTo("Track 2");
        assertThat(service.getTracks()).hasSize(2);

        TimelineTrack track3 = service.addTrack();
        assertThat(track3.getName()).isEqualTo("Track 3");
        assertThat(service.getTracks()).hasSize(3);
    }

    @Test
    @DisplayName("Sollte Track 2 auch nach Umbenennen von Track 1 erzeugen")
    void shouldGenerateTrackTwoEvenIfTrackOneIsRenamed() {
        TimelineService service = new TimelineService();
        TimelineTrack track1 = service.getTracks().get(0);

        service.renameTrack(track1.getId(), "Test");
        assertThat(track1.getName()).isEqualTo("Test");

        TimelineTrack track2 = service.addTrack();
        assertThat(track2.getName()).isEqualTo("Track 2");
    }

    @Test
    @DisplayName("Sollte Track umbenennen und Validierung durchführen")
    void shouldRenameTrackWithValidation() {
        TimelineService service = new TimelineService();
        String trackId = service.getTracks().get(0).getId();

        service.renameTrack(trackId, "Showtanz 2026");
        assertThat(service.findTrackById(trackId)).isPresent();
        assertThat(service.findTrackById(trackId).get().getName()).isEqualTo("Showtanz 2026");

        assertThatThrownBy(() -> service.renameTrack(trackId, null))
                .isInstanceOf(NullPointerException.class);

        assertThatThrownBy(() -> service.renameTrack(trackId, "   "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Sollte Mute-Status umschalten und Listener benachrichtigen")
    void shouldToggleMuteAndNotifyListeners() {
        TimelineService service = new TimelineService();
        String trackId = service.getTracks().get(0).getId();

        AtomicInteger changeEvents = new AtomicInteger();
        service.addChangeListener(changeEvents::incrementAndGet);

        boolean muted = service.toggleTrackMute(trackId);
        assertThat(muted).isTrue();
        assertThat(service.findTrackById(trackId).get().isMuted()).isTrue();
        assertThat(changeEvents.get()).isEqualTo(1);

        muted = service.toggleTrackMute(trackId);
        assertThat(muted).isFalse();
        assertThat(service.findTrackById(trackId).get().isMuted()).isFalse();
        assertThat(changeEvents.get()).isEqualTo(2);
    }

    @Test
    @DisplayName("Sollte Solo-Status umschalten und Listener benachrichtigen")
    void shouldToggleSoloAndNotifyListeners() {
        TimelineService service = new TimelineService();
        String trackId = service.getTracks().get(0).getId();

        AtomicInteger changeEvents = new AtomicInteger();
        service.addChangeListener(changeEvents::incrementAndGet);

        boolean solo = service.toggleTrackSolo(trackId);
        assertThat(solo).isTrue();
        assertThat(service.findTrackById(trackId).get().isSolo()).isTrue();
        assertThat(changeEvents.get()).isEqualTo(1);

        solo = service.toggleTrackSolo(trackId);
        assertThat(solo).isFalse();
        assertThat(service.findTrackById(trackId).get().isSolo()).isFalse();
        assertThat(changeEvents.get()).isEqualTo(2);
    }

    @Test
    @DisplayName("Sollte Hörbarkeit (Audibility) anhand von Mute und Solo korrekt berechnen")
    void shouldEvaluateTrackAudibilityWithMuteAndSolo() {
        TimelineService service = new TimelineService();
        TimelineTrack track1 = service.getTracks().get(0);
        TimelineTrack track2 = service.addTrack("Track 2");
        TimelineTrack track3 = service.addTrack("Track 3");

        // Zustand 1: Standard (alle ungemutet, kein Solo) -> Alle hörbar
        assertThat(service.isTrackAudible(track1.getId())).isTrue();
        assertThat(service.isTrackAudible(track2.getId())).isTrue();
        assertThat(service.isTrackAudible(track3.getId())).isTrue();

        // Zustand 2: Track 1 gemutet -> Track 1 unhörbar, Track 2 & 3 hörbar
        service.toggleTrackMute(track1.getId());
        assertThat(service.isTrackAudible(track1.getId())).isFalse();
        assertThat(service.isTrackAudible(track2.getId())).isTrue();
        assertThat(service.isTrackAudible(track3.getId())).isTrue();

        // Mute wieder aufheben
        service.toggleTrackMute(track1.getId());

        // Zustand 3: Track 2 auf Solo -> Nur Track 2 ist hörbar
        service.toggleTrackSolo(track2.getId());
        assertThat(service.isTrackAudible(track1.getId())).isFalse();
        assertThat(service.isTrackAudible(track2.getId())).isTrue();
        assertThat(service.isTrackAudible(track3.getId())).isFalse();

        // Zustand 4: Track 2 und Track 3 auf Solo -> Track 2 und Track 3 hörbar, Track 1 unhörbar
        service.toggleTrackSolo(track3.getId());
        assertThat(service.isTrackAudible(track1.getId())).isFalse();
        assertThat(service.isTrackAudible(track2.getId())).isTrue();
        assertThat(service.isTrackAudible(track3.getId())).isTrue();

        // Zustand 5: Track 2 ist Solo, aber zusätzlich Mute -> Track 2 unhörbar!
        service.toggleTrackMute(track2.getId());
        assertThat(service.isTrackAudible(track2.getId())).isFalse();
        assertThat(service.isTrackAudible(track3.getId())).isTrue();
    }

    @Test
    @DisplayName("Sollte Tracks entfernen können")
    void shouldRemoveTrack() {
        TimelineService service = new TimelineService();
        TimelineTrack track2 = service.addTrack();
        assertThat(service.getTracks()).hasSize(2);

        boolean removed = service.removeTrack(track2.getId());
        assertThat(removed).isTrue();
        assertThat(service.getTracks()).hasSize(1);
    }

    @Test
    @DisplayName("Sollte maximale Gesamtlaufzeit unter Berücksichtigung von Clip-Offsets (startTimeMs) berechnen")
    void shouldCalculateMaxTimelineDurationWithOffsets() {
        TimelineService service = new TimelineService();
        TimelineTrack track1 = service.getTracks().get(0);
        track1.setSongName("track1.mp3");
        track1.setDurationMs(60_000L);
        track1.setStartTimeMs(0L);

        assertThat(service.getMaxTimelineDurationMs()).isEqualTo(60_000L);

        TimelineTrack track2 = service.addTrack("Track 2");
        track2.setSongName("track2.mp3");
        track2.setDurationMs(40_000L);
        track2.setStartTimeMs(30_000L); // Endet bei 70.000 ms

        assertThat(service.getMaxTimelineDurationMs()).isEqualTo(70_000L);
    }

    @Test
    @DisplayName("Sollte Startzeit (startTimeMs) einer Spur verschieben und Listener benachrichtigen")
    void shouldSetTrackStartTimeMsAndNotifyListeners() {
        TimelineService service = new TimelineService();
        String trackId = service.getTracks().get(0).getId();

        AtomicInteger changeEvents = new AtomicInteger();
        service.addChangeListener(changeEvents::incrementAndGet);

        boolean updated = service.setTrackStartTimeMs(trackId, 12_500L);
        assertThat(updated).isTrue();
        assertThat(service.findTrackById(trackId).get().getStartTimeMs()).isEqualTo(12_500L);
        assertThat(changeEvents.get()).isEqualTo(1);

        // Ungültige Track-ID
        boolean notFound = service.setTrackStartTimeMs("unknown-id", 5000L);
        assertThat(notFound).isFalse();
    }

    @Test
    @DisplayName("Sollte Verschiebung der Track-Startzeit während aktiver Wiedergabe ablehnen")
    void shouldRejectTrackStartTimeChangeDuringPlayback() {
        TimelineService service = new TimelineService();
        TimelineTrack track1 = service.getTracks().get(0);
        track1.setSongName("test.mp3");
        track1.setDurationMs(60_000L);
        track1.setStartTimeMs(0L);

        // Simulation von Wiedergabe
        service.startPlayback();
        assertThat(service.isPlaying()).isTrue();

        // Startzeit darf während Wiedergabe NICHT verschoben werden
        boolean changed = service.setTrackStartTimeMs(track1.getId(), 5000L);
        assertThat(changed).isFalse();
        assertThat(track1.getStartTimeMs()).isEqualTo(0L);

        // Wiedergabe stoppen -> jetzt muss Verschiebung wieder erlaubt sein
        service.stopPlayback();
        assertThat(service.isPlaying()).isFalse();

        boolean changedAfterStop = service.setTrackStartTimeMs(track1.getId(), 5000L);
        assertThat(changedAfterStop).isTrue();
        assertThat(track1.getStartTimeMs()).isEqualTo(5000L);

        // Sofortiger Resync bei Stop
        assertThatCode(() -> service.resyncTrackImmediate(track1.getId())).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Sollte Track-Clip-Farbe setzen und Listener benachrichtigen")
    void shouldSetTrackClipColorAndNotifyListeners() {
        TimelineService service = new TimelineService();
        TimelineTrack track1 = service.getTracks().get(0);

        final boolean[] notified = new boolean[]{false};
        service.addChangeListener(() -> notified[0] = true);

        boolean updated = service.setTrackClipColor(track1.getId(), "#38BDF8");
        assertThat(updated).isTrue();
        assertThat(track1.getColorHex()).isEqualTo("#38BDF8");
        assertThat(notified[0]).isTrue();

        // Ungültige ID
        boolean notFound = service.setTrackClipColor("unknown-id", "#EF4444");
        assertThat(notFound).isFalse();
    }

    @Test
    @DisplayName("Sollte Szenen-Clip von Timeline löschen ohne SceneService zu beeinflussen")
    void shouldRemoveSceneClipFromTimelineWithoutAffectingSceneService() {
        DmxService dmxService = new DmxService();
        SceneService sceneService = new SceneService(dmxService);
        sceneService.registerScene(new de.exit.jdmx.core.model.SceneDefinition("scene-1", "Intro Look", 0, java.util.Map.of(1, java.util.Map.of(1, 255))));

        TimelineService service = new TimelineService();
        service.setSceneService(sceneService);

        TimelineTrack sceneTrack = service.addSceneTrack("scene-1", "Intro Look", 1000L, 5000L);
        assertThat(service.getTracks()).hasSize(2);
        assertThat(sceneTrack.hasScene()).isTrue();

        boolean removed = service.removeClip(sceneTrack.getId());
        assertThat(removed).isTrue();

        // Spur von der Timeline entfernt
        assertThat(service.getTracks()).hasSize(1);
        assertThat(service.findTrackById(sceneTrack.getId())).isEmpty();

        // Szene im SceneService (Project Explorer) bleibt 100% erhalten!
        assertThat(sceneService.getScene("scene-1")).isNotNull();
        assertThat(sceneService.getScene("scene-1").getName()).isEqualTo("Intro Look");
    }

    @Test
    @DisplayName("Sollte Song-Clip von Timeline löschen ohne importierte Songs im Explorer zu beeinflussen")
    void shouldRemoveSongClipFromTimelineWithoutAffectingImportedSongs() {
        TimelineService service = new TimelineService();
        java.io.File dummySong = new java.io.File("test_song.mp3");
        service.importSong(dummySong);
        assertThat(service.getImportedSongs()).contains(dummySong);

        TimelineTrack track1 = service.getTracks().get(0);
        service.assignSongToTrack(track1.getId(), dummySong);
        assertThat(track1.hasSong()).isTrue();

        boolean removed = service.removeClip(track1.getId());
        assertThat(removed).isTrue();

        // Clip auf der Timeline gelöscht
        assertThat(track1.hasSong()).isFalse();
        assertThat(track1.getSongFile()).isNull();

        // Datei in importierten Songs (Explorer) bleibt 100% erhalten!
        assertThat(service.getImportedSongs()).contains(dummySong);
    }

    @Test
    @DisplayName("Sollte Master-BPM bei Liedwechsel im Medley anpassen und in Erzählpausen beibehalten")
    void shouldUpdateMasterBpmOnMedleyPlaybackAndKeepDuringPause() {
        TimelineService service = new TimelineService();
        TimelineTrack track1 = service.getTracks().get(0);
        track1.setSongName("showtanz_medley.mp3");
        track1.setDurationMs(8000L);
        track1.setStartTimeMs(0L);
        track1.setBpmPerSecond(new int[]{124, 124, 124, 0, 0, 140, 140, 140});

        java.util.List<Integer> reportedBpms = new java.util.ArrayList<>();
        service.setOnActiveSongBpmChanged(reportedBpms::add);

        // Lied 1 (124 BPM)
        service.evaluateSongBpmPlayback(500L);
        assertThat(reportedBpms).containsExactly(124);

        // Weiter in Lied 1 -> kein erneutes Feuern
        service.evaluateSongBpmPlayback(1500L);
        assertThat(reportedBpms).containsExactly(124);

        // Erzählmoment (0 BPM) -> Tempo bleibt bei 124, nichts wird überschrieben
        service.evaluateSongBpmPlayback(3500L);
        assertThat(reportedBpms).containsExactly(124);

        // Lied 2 setzt ein (140 BPM) -> sofortige Umschaltung auf 140
        service.evaluateSongBpmPlayback(5500L);
        assertThat(reportedBpms).containsExactly(124, 140);
    }
}
