package de.exit.jdmx.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-Tests für {@link TempoService} (Master-BPM, Tap-Tempo-Berechnung und Beat-Clock).
 */
class TempoServiceTest {

    private TempoService tempoService;

    @BeforeEach
    void setUp() {
        tempoService = new TempoService(false);
    }

    @AfterEach
    void tearDown() {
        if (tempoService != null) {
            tempoService.close();
        }
    }

    @Test
    @DisplayName("Sollte mit 120 BPM starten und Werte auf 30..300 begrenzen")
    void shouldStartAtDefaultAndClampBpm() {
        assertThat(tempoService.getMasterBpm()).isEqualTo(120);

        tempoService.setMasterBpm(145);
        assertThat(tempoService.getMasterBpm()).isEqualTo(145);

        tempoService.setMasterBpm(5);
        assertThat(tempoService.getMasterBpm()).isEqualTo(30);

        tempoService.setMasterBpm(999);
        assertThat(tempoService.getMasterBpm()).isEqualTo(300);
    }

    @Test
    @DisplayName("Sollte BPM aus Tap-Zeitstempeln berechnen und Pausen über 2000ms zurücksetzen")
    void shouldComputeBpmFromTapsAndResetAfterPause() {
        tempoService.recordTapAt(1_000L);
        assertThat(tempoService.getMasterBpm()).isEqualTo(120);

        tempoService.recordTapAt(1_400L);
        assertThat(tempoService.getMasterBpm()).isEqualTo(150);

        tempoService.recordTapAt(1_800L);
        assertThat(tempoService.getMasterBpm()).isEqualTo(150);

        // Lange Pause (> 2000 ms) startet neue Tap-Serie ohne Sprung
        tempoService.recordTapAt(5_000L);
        assertThat(tempoService.getMasterBpm()).isEqualTo(150);

        // Neuer Takt mit 600 ms Abstand = 100 BPM
        tempoService.recordTapAt(5_600L);
        assertThat(tempoService.getMasterBpm()).isEqualTo(100);
    }

    @Test
    @DisplayName("Sollte Beat-Listener im Takt der Master-Clock benachrichtigen")
    void shouldNotifyBeatListenersAtMasterTempo() throws InterruptedException {
        tempoService.setMasterBpm(300); // 200 ms Intervall
        CountDownLatch latch = new CountDownLatch(3);
        tempoService.addBeatListener(latch::countDown);

        tempoService.startClock();
        boolean reached = latch.await(1500, TimeUnit.MILLISECONDS);
        tempoService.stopClock();

        assertThat(reached).isTrue();
    }

    @Test
    @DisplayName("Sollte bei tap() sofort Beat-Impuls und BPM-Listener auslösen")
    void shouldTriggerImmediateBeatAndBpmListenersOnTap() {
        AtomicInteger beatCount = new AtomicInteger(0);
        AtomicInteger lastBpm = new AtomicInteger(0);
        tempoService.addBeatListener(beatCount::incrementAndGet);
        tempoService.addBpmChangeListener(lastBpm::set);

        tempoService.recordTapAt(1_000L);
        assertThat(beatCount.get()).isEqualTo(1);

        tempoService.recordTapAt(1_500L);
        assertThat(beatCount.get()).isEqualTo(2);
        assertThat(lastBpm.get()).isEqualTo(120);
    }
}
