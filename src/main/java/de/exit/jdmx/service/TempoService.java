package de.exit.jdmx.service;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;

/**
 * Zentraler Core-Service für globales Master-Tempo (BPM), Tap-Tempo-Berechnung und Beat-Clock.
 * <p>
 * Verwaltet die globale BPM-Vorgabe ({@value #MIN_BPM}–{@value #MAX_BPM} BPM), berechnet
 * aus aufeinanderfolgenden Tap-Zeitstempeln das geglättete Tempo und liefert periodische
 * Beat-Impulse zur Synchronisation von UI-Feedback (HeaderBar) und {@link ChaserService}.
 * </p>
 */
public class TempoService implements AutoCloseable {

    /** Minimal zulässiger Master-BPM-Wert. */
    public static final int MIN_BPM = 30;
    /** Maximal zulässiger Master-BPM-Wert. */
    public static final int MAX_BPM = 300;
    /** Standard-BPM-Wert beim Start. */
    public static final int DEFAULT_BPM = 120;
    /** Maximale Pause zwischen zwei Taps (ms), bevor eine neue Tap-Serie beginnt. */
    public static final long TAP_RESET_THRESHOLD_MS = 2_000L;

    private final AtomicInteger masterBpm = new AtomicInteger(DEFAULT_BPM);
    private final List<IntConsumer> bpmChangeListeners = new CopyOnWriteArrayList<>();
    private final List<Runnable> beatListeners = new CopyOnWriteArrayList<>();

    private final ScheduledExecutorService clockExecutor;
    private final Object lock = new Object();

    private long lastTapTimestampMs = -1L;
    private double smoothedIntervalMs = -1.0;
    private ScheduledFuture<?> clockTask;
    private boolean clockRunning = false;

    /**
     * Erstellt einen neuen {@link TempoService} und startet die Beat-Clock automatisch.
     */
    public TempoService() {
        this(true);
    }

    /**
     * Erstellt einen neuen {@link TempoService}.
     *
     * @param autoStartClock {@code true}, um die periodische Beat-Clock sofort zu starten
     */
    public TempoService(boolean autoStartClock) {
        this.clockExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "Tempo-Master-Clock");
            t.setDaemon(true);
            return t;
        });
        if (autoStartClock) {
            startClock();
        }
    }

    /**
     * Erfasst einen Tap mit der aktuellen Systemzeit, aktualisiert ggf. die Master-BPM
     * und synchronisiert den Beat-Takt sofort auf diesen Tap (Phase-Lock).
     */
    public void tap() {
        recordTapAt(System.currentTimeMillis());
    }

    /**
     * Erfasst einen Tap zum angegebenen Zeitstempel (ms), berechnet bei gültigem Intervall
     * die geglättete BPM und löst sofort einen Beat-Impuls aus.
     *
     * @param timestampMillis Zeitstempel des Taps in Millisekunden
     */
    public void recordTapAt(long timestampMillis) {
        Integer updatedBpm = null;
        synchronized (lock) {
            if (lastTapTimestampMs > 0L) {
                long delta = timestampMillis - lastTapTimestampMs;
                if (delta > 0L && delta <= TAP_RESET_THRESHOLD_MS) {
                    smoothedIntervalMs = smoothedIntervalMs < 0.0
                            ? delta
                            : (smoothedIntervalMs * 0.4 + delta * 0.6);
                    updatedBpm = clampBpm((int) Math.round(60_000.0 / smoothedIntervalMs));
                } else if (delta > TAP_RESET_THRESHOLD_MS) {
                    smoothedIntervalMs = -1.0;
                }
            }
            lastTapTimestampMs = timestampMillis;
        }

        if (updatedBpm != null) {
            setMasterBpm(updatedBpm, false);
        }
        notifyBeat();
        synchronized (lock) {
            if (clockRunning) {
                rescheduleClockLocked();
            }
        }
    }

    /**
     * Liefert das aktuelle Master-Tempo in Beats per Minute (BPM).
     *
     * @return Master-BPM im Bereich {@value #MIN_BPM}..{@value #MAX_BPM}
     */
    public int getMasterBpm() {
        return masterBpm.get();
    }

    /**
     * Liefert die aktuelle Beat-Intervalldauer in Millisekunden.
     *
     * @return Intervall zwischen zwei Beats in Millisekunden
     */
    public int getBeatIntervalMs() {
        return (int) Math.max(100L, Math.round(60_000.0 / masterBpm.get()));
    }

    /**
     * Setzt das Master-Tempo (begrenzt auf {@value #MIN_BPM}..{@value #MAX_BPM}) und passt
     * eine laufende Beat-Clock entsprechend an.
     *
     * @param bpm Neuer BPM-Wert
     */
    public void setMasterBpm(int bpm) {
        setMasterBpm(bpm, true);
    }

    private void setMasterBpm(int bpm, boolean reschedule) {
        int clamped = clampBpm(bpm);
        masterBpm.set(clamped);
        for (IntConsumer listener : bpmChangeListeners) {
            listener.accept(clamped);
        }
        if (reschedule) {
            synchronized (lock) {
                if (clockRunning) {
                    rescheduleClockLocked();
                }
            }
        }
    }

    /**
     * Startet die periodische Beat-Clock im aktuellen Master-Tempo.
     */
    public void startClock() {
        synchronized (lock) {
            clockRunning = true;
            rescheduleClockLocked();
        }
    }

    /**
     * Stoppt die periodische Beat-Clock.
     */
    public void stopClock() {
        synchronized (lock) {
            clockRunning = false;
            if (clockTask != null) {
                clockTask.cancel(false);
                clockTask = null;
            }
        }
    }

    private void rescheduleClockLocked() {
        if (clockTask != null) {
            clockTask.cancel(false);
        }
        if (clockExecutor.isShutdown()) {
            return;
        }
        long intervalMs = getBeatIntervalMs();
        clockTask = clockExecutor.scheduleAtFixedRate(
                this::notifyBeat,
                intervalMs,
                intervalMs,
                TimeUnit.MILLISECONDS
        );
    }

    private void notifyBeat() {
        for (Runnable listener : beatListeners) {
            try {
                listener.run();
            } catch (Exception ignored) {
                // Isoliere einzelne UI-/Listener-Fehler von der Master-Clock
            }
        }
    }

    /**
     * Registriert einen Listener für Änderungen des Master-BPM-Werts.
     *
     * @param listener Callback mit dem neuen BPM-Wert
     */
    public void addBpmChangeListener(IntConsumer listener) {
        if (listener != null) {
            bpmChangeListeners.add(listener);
        }
    }

    /**
     * Registriert einen Listener für periodische Beat-Impulse.
     *
     * @param listener Callback bei jedem Beat
     */
    public void addBeatListener(Runnable listener) {
        if (listener != null) {
            beatListeners.add(listener);
        }
    }

    private static int clampBpm(int bpm) {
        return Math.max(MIN_BPM, Math.min(MAX_BPM, bpm));
    }

    @Override
    public void close() {
        stopClock();
        clockExecutor.shutdownNow();
    }
}
