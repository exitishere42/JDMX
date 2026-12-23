package de.exit.jdmx.service;

import de.exit.sound2light.api.MusicFrame;
import de.exit.sound2light.api.Sound2LightEngine;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Service zur Ansteuerung der {@link Sound2LightEngine} in JDMX.
 * Kapselt den Aktivierungszustand (Toggle), BPM- und Beat-Auswertung sowie Listener-Benachrichtigungen.
 */
public class Sound2LightService {

    /** Listener-Interface für Status-, BPM- und Beat-Updates. */
    @FunctionalInterface
    public interface StateListener {
        /**
         * Wird aufgerufen, wenn sich Aktivierungszustand, BPM oder Beat-Status ändern.
         *
         * @param enabled    {@code true}, wenn die Engine aktiv ist
         * @param bpm        aktuell erkannte BPM
         * @param beatActive {@code true}, wenn gerade ein Beat ausgelöst wurde
         */
        void onStateChanged(boolean enabled, double bpm, boolean beatActive);
    }

    private final Sound2LightEngine engine;
    private final AtomicBoolean enabled = new AtomicBoolean(false);
    private final List<StateListener> listeners = new CopyOnWriteArrayList<>();

    /**
     * Erstellt einen neuen {@link Sound2LightService} mit Standard-Sample-Rate (44100 Hz).
     */
    public Sound2LightService() {
        this.engine = Sound2LightEngine.withDefaults(44100);
        this.engine.addBeatListener(this::handleBeat);
    }

    private void handleBeat(MusicFrame frame) {
        if (!enabled.get()) {
            return;
        }
        notifyListeners(true, frame.bpm(), true);
    }

    /**
     * Schaltet die Sound2Light-Engine um (Ein/Aus).
     *
     * @return der neue Aktivierungszustand
     */
    public boolean toggle() {
        boolean next = !enabled.get();
        setEnabled(next);
        return next;
    }

    /**
     * Setzt den Aktivierungszustand der Sound2Light-Engine explizit.
     *
     * @param active {@code true} zum Aktivieren, {@code false} zum Deaktivieren
     */
    public void setEnabled(boolean active) {
        enabled.set(active);
        notifyListeners(active, getBpm(), false);
    }

    /**
     * Gibt zurück, ob die Sound2Light-Engine aktuell aktiv ist.
     *
     * @return {@code true}, wenn aktiv
     */
    public boolean isEnabled() {
        return enabled.get();
    }

    /**
     * Liefert die aktuell von der Engine erkannte BPM.
     *
     * @return BPM-Wert (0.0, falls noch kein Takt erkannt wurde)
     */
    public double getBpm() {
        return engine.getBpm();
    }

    /**
     * Gibt zurück, ob aktuell ein Beat aktiv ist.
     *
     * @return {@code true}, wenn ein Beat aktiv ist
     */
    public boolean isBeatActive() {
        return enabled.get() && engine.isBeatActive();
    }

    /**
     * Füttert die Engine mit neuen Audio-Samples, sofern sie aktiviert ist.
     *
     * @param samples     Mono-PCM-Samples (-1.0 .. 1.0)
     * @param sampleRate  Abtastrate in Hz
     * @param timestampMs Zeitstempel in Millisekunden
     */
    public void pushSamples(float[] samples, double sampleRate, long timestampMs) {
        if (!enabled.get() || samples == null || samples.length == 0) {
            return;
        }
        engine.pushSamples(samples, sampleRate, timestampMs);
        MusicFrame frame = engine.getCurrentMusicFrame();
        double bpm = frame != null ? frame.bpm() : engine.getBpm();
        boolean beat = frame != null && frame.beatTriggered();
        notifyListeners(true, bpm, beat);
    }

    /**
     * Registriert einen Listener für Status-, BPM- und Beat-Änderungen.
     *
     * @param listener der zu registrierende Listener
     */
    public void addStateListener(StateListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    private void notifyListeners(boolean isEnabled, double bpm, boolean beatActive) {
        for (StateListener listener : listeners) {
            listener.onStateChanged(isEnabled, bpm, beatActive);
        }
    }
}
