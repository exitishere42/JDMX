package de.exit.jdmx.service;

import de.exit.jdmx.core.model.FixtureInstance;
import de.exit.sound2light.api.EnergyThresholds;
import de.exit.sound2light.api.FixtureDescriptor;
import de.exit.sound2light.api.FixtureOutput;
import de.exit.sound2light.api.FixtureRole;
import de.exit.sound2light.api.LightingFrame;
import de.exit.sound2light.api.LightingLocks;
import de.exit.sound2light.api.MotionRange;
import de.exit.sound2light.api.MovementPattern;
import de.exit.sound2light.api.MusicFrame;
import de.exit.sound2light.api.Sound2LightEngine;
import de.exit.sound2light.director.ShowDirector;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.TargetDataLine;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Service zur Ansteuerung der {@link Sound2LightEngine} und des {@link ShowDirector} in JDMX.
 * Kapselt Audio-Capture (PC-Sound / Line-In), Takt-/Frequenzanalyse, HTP/LTP-DMX-Ausgabe
 * sowie Listener-Benachrichtigungen für die UI.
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

    private static final double SAMPLE_RATE = 44100.0;
    private static final int[][] COLOR_PALETTE = {
            {255, 0, 0},     // 0: Rot
            {255, 128, 0},   // 1: Amber/Orange
            {255, 255, 0},   // 2: Gelb
            {0, 255, 0},     // 3: Grün
            {0, 255, 255},   // 4: Cyan
            {0, 80, 255},    // 5: Blau
            {180, 0, 255},   // 6: Violett/UV
            {255, 0, 140},   // 7: Magenta
            {255, 255, 255}  // 8: Weiß
    };

    private final Sound2LightEngine engine;
    private final ShowDirector showDirector;
    private final AtomicBoolean enabled = new AtomicBoolean(false);
    private final List<StateListener> listeners = new CopyOnWriteArrayList<>();

    private final Map<String, double[]> smoothedFixtureState = new ConcurrentHashMap<>();
    private double motionPhase = 0.0;
    private long lastTickNanos = 0L;

    private volatile DmxService dmxService;
    private volatile ProjectExplorerService explorerService;
    private volatile String selectedAudioSource = "PC-Sound";

    private Thread audioCaptureThread;
    private volatile TargetDataLine activeLine;
    private volatile Process activeAudioProcess;
    private ScheduledExecutorService dmxTickExecutor;

    /**
     * Erstellt einen neuen {@link Sound2LightService} mit Standard-Sample-Rate (44100 Hz).
     */
    public Sound2LightService() {
        this.engine = Sound2LightEngine.withDefaults((int) SAMPLE_RATE);
        this.showDirector = new ShowDirector(COLOR_PALETTE.length);
        this.engine.addBeatListener(this::handleBeat);
    }

    /**
     * Verknüpft den Service mit {@link DmxService} und {@link FixtureService} für die Live-DMX-Ausgabe.
     *
     * @param dmxService     der DMX-Service
     * @param fixtureService der Fixture-Service
     */
    public void bindDmxAndFixtures(DmxService dmxService, ProjectExplorerService explorerService) {
        this.dmxService = dmxService;
        this.explorerService = explorerService;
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
     * Setzt den Aktivierungszustand der Sound2Light-Engine explizit und startet/stoppt Audio-Capture & DMX-Loop.
     *
     * @param active {@code true} zum Aktivieren, {@code false} zum Deaktivieren
     */
    public void setEnabled(boolean active) {
        enabled.set(active);
        if (active) {
            if (dmxService != null) {
                dmxService.clearManualOverrides();
                dmxService.clearBlackoutFlag();
            }
            lastTickNanos = System.nanoTime();
            startAudioCapture();
            startDmxLoop();
        } else {
            stopAudioCapture();
            stopDmxLoop();
            smoothedFixtureState.clear();
        }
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
     * Setzt den Input-Gain (Vorverstärkung) der Sound2Light-Engine (geklemmt auf {@code 0.1..6.0}).
     *
     * @param gain Verstärkungsfaktor
     */
    public void setInputGain(double gain) {
        double clamped = Math.max(0.1, Math.min(6.0, Math.round(gain * 10.0) / 10.0));
        engine.setInputGain(clamped);
    }

    /**
     * Liefert den aktuellen Input-Gain der Sound2Light-Engine.
     *
     * @return Verstärkungsfaktor ({@code 0.1..6.0})
     */
    public double getInputGain() {
        return engine.getInputGain();
    }

    /**
     * Liefert die aktuellen {@link EnergyThresholds} des {@link ShowDirector}.
     *
     * @return aktuelle Schwellwerte
     */
    public EnergyThresholds getEnergyThresholds() {
        EnergyThresholds current = showDirector.getEnergyThresholds();
        return current != null ? current : EnergyThresholds.defaults();
    }

    /**
     * Setzt die {@link EnergyThresholds} am {@link ShowDirector} und klemmt alle Werte auf ihre gültigen Bereiche.
     * Bei {@code null} werden die Standardwerte ({@link EnergyThresholds#defaults()}) gesetzt.
     *
     * @param thresholds die neuen Schwellwerte
     */
    public void setEnergyThresholds(EnergyThresholds thresholds) {
        if (thresholds == null) {
            showDirector.setEnergyThresholds(EnergyThresholds.defaults());
            return;
        }
        EnergyThresholds clamped = new EnergyThresholds(
                clampThreshold(thresholds.quietMax(), 0.05, 0.40),
                clampThreshold(thresholds.kickMinPeak(), 0.10, 0.70),
                clampThreshold(thresholds.kickToMidRatio(), 1.00, 3.00),
                clampThreshold(thresholds.peakMinEnergy(), 0.30, 0.90),
                clampThreshold(thresholds.peakRelativeRatio(), 1.05, 2.00)
        );
        showDirector.setEnergyThresholds(clamped);
    }

    /**
     * Setzt alle {@link EnergyThresholds} am {@link ShowDirector} auf die Standardwerte zurück.
     */
    public void resetEnergyThresholds() {
        showDirector.setEnergyThresholds(EnergyThresholds.defaults());
    }

    private static double clampThreshold(double value, double min, double max) {
        return Math.max(min, Math.min(max, Math.round(value * 100.0) / 100.0));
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
     * Liefert das aktuelle {@link MusicFrame} mit Sub/Kick/Mid/High-Energien und BPM.
     *
     * @return aktuelles {@link MusicFrame}
     */
    public MusicFrame getCurrentMusicFrame() {
        return engine.getCurrentMusicFrame();
    }

    /**
     * Liefert die aktuellen Live-Diagnose- und 24-Band-Spektrumdaten der {@link Sound2LightEngine}.
     *
     * @return {@link de.exit.sound2light.api.EngineDiagnostics}
     */
    public de.exit.sound2light.api.EngineDiagnostics getDiagnostics() {
        return engine.getDiagnostics();
    }

    /**
     * Liefert die aktuelle {@link ShowDirector.EnergyMood}.
     *
     * @return aktuelle Stimmung
     */
    public ShowDirector.EnergyMood getCurrentMood() {
        MusicFrame frame = engine.getCurrentMusicFrame();
        if (frame != null) {
            return ShowDirector.classifyMood(frame);
        }
        return showDirector.getCurrentMood();
    }

    /**
     * Liefert die {@link LightingLocks} der Engine (Farbe, Bewegung, Strobe).
     *
     * @return {@link LightingLocks}
     */
    public LightingLocks getLocks() {
        return engine.getLocks();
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
     * Integriert die Bewegungsphase inkrementell auf ({@code motionPhase += dt * speedFactor * 1.4}).
     *
     * @param dtSeconds   verstrichene Zeit in Sekunden
     * @param speedFactor Geschwindigkeitsfaktor
     * @return die aktualisierte Bewegungsphase
     */
    public double advanceMotionPhase(double dtSeconds, double speedFactor) {
        motionPhase += Math.max(0.0, dtSeconds) * Math.max(0.0, speedFactor) * 1.4;
        return motionPhase;
    }

    /**
     * Lineare Interpolation (Lerp) zum weichen Glätten kontinuierlicher DMX-Werte.
     *
     * @param current aktueller Wert
     * @param target  Zielwert
     * @param alpha   Glättungsfaktor (0..1)
     * @return geglätteter Wert
     */
    public static double lerp(double current, double target, double alpha) {
        double a = Math.max(0.0, Math.min(1.0, alpha));
        return current + (target - current) * a;
    }

    /**
     * Wandelt einen normalisierten Strobe-Wert ohne Glättung sofort in {@code 0} oder {@code 255} um.
     *
     * @param strobeValue normalisierter Strobe-Wert (0.0 .. 1.0)
     * @return {@code 255} ab {@code >= 0.5}, sonst {@code 0}
     */
    public static int toStrobeDmx(double strobeValue) {
        return strobeValue >= 0.5 ? 255 : 0;
    }

    /**
     * Invertiert optional einen 0..255 DMX-Wert (für Pan/Tilt-Invertierung im {@link de.exit.sound2light.api.GroupProfile}).
     *
     * @param value  der DMX-Wert (0..255)
     * @param invert {@code true} für {@code 255.0 - value}
     * @return der ggf. invertierte Wert
     */
    public static double applyInvert(double value, boolean invert) {
        return invert ? (255.0 - value) : value;
    }

    /**
     * Berechnet den Strobe-DMX-Wert unter Berücksichtigung von {@code allowStrobe} (niemals geglättet).
     *
     * @param strobeValue normalisierter Strobe-Wert (0.0 .. 1.0)
     * @param allowStrobe {@code true}, wenn Strobe für diese Gruppe erlaubt ist
     * @return {@code 0} oder {@code 255}
     */
    public static int applyStrobeProfile(double strobeValue, boolean allowStrobe) {
        return allowStrobe ? toStrobeDmx(strobeValue) : 0;
    }

    /**
     * Hebt alle manuellen JDMX-Overrides auf, sodass alle aktiven Gruppen wieder von Sound2Light gesteuert werden.
     */
    public void clearManualOverrides() {
        if (dmxService != null) {
            dmxService.clearManualOverrides();
        }
    }

    /**
     * Liefert alle konfigurierten Device Groups aus dem {@link ProjectExplorerService}.
     *
     * @return Liste der Gruppen-Items
     */
    public List<de.exit.jdmx.core.model.ExplorerItem> getDeviceGroups() {
        if (explorerService == null) {
            return List.of();
        }
        return explorerService.getItemsInFolder(ProjectExplorerService.FOLDER_GROUPS_ID);
    }

    /**
     * Listet alle verfügbaren Audio-Eingangsquellen (Line-In / Mikrofon / Loopback) auf.
     *
     * @return Liste der Quellennamen
     */
    public List<String> listAudioSources() {
        List<String> sources = new ArrayList<>();
        sources.add("PC-Sound");
        sources.add("Standard");
        AudioFormat format = new AudioFormat((float) SAMPLE_RATE, 16, 1, true, false);
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);
        for (Mixer.Info mixerInfo : AudioSystem.getMixerInfo()) {
            try {
                Mixer mixer = AudioSystem.getMixer(mixerInfo);
                if (mixer.isLineSupported(info)) {
                    sources.add(mixerInfo.getName());
                }
            } catch (Exception ignored) {
            }
        }
        return sources;
    }

    /**
     * Setzt die ausgewählte Audioquelle und startet bei aktivem Zustand das Capture neu.
     *
     * @param sourceName Name der Audioquelle
     */
    public void setSelectedAudioSource(String sourceName) {
        this.selectedAudioSource = (sourceName == null || sourceName.isBlank()) ? "Standard" : sourceName;
        if (enabled.get()) {
            stopAudioCapture();
            startAudioCapture();
        }
    }

    /**
     * Liefert den Namen der aktuell ausgewählten Audioquelle.
     *
     * @return Name der Audioquelle
     */
    public String getSelectedAudioSource() {
        return selectedAudioSource;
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

    private void startAudioCapture() {
        if (audioCaptureThread != null && audioCaptureThread.isAlive()) {
            return;
        }
        audioCaptureThread = new Thread(() -> {
            if ("PC-Sound".equals(selectedAudioSource)) {
                if (isLinux()) {
                    runLinuxPulseLoopback();
                    return;
                }
                if (isWindows()) {
                    WindowsWasapiLoopback.captureLoop(enabled::get,
                            (samples, sr) -> pushSamples(samples, sr, System.currentTimeMillis()));
                    return;
                }
            }
            AudioFormat format = new AudioFormat((float) SAMPLE_RATE, 16, 1, true, false);
            try {
                TargetDataLine line = openTargetLine(format);
                if (line == null) {
                    return;
                }
                activeLine = line;
                line.open(format);
                line.start();
                byte[] buffer = new byte[2048];
                float[] samples = new float[1024];
                while (enabled.get() && !Thread.currentThread().isInterrupted()) {
                    int read = line.read(buffer, 0, buffer.length);
                    if (read > 1) {
                        int sampleCount = read / 2;
                        for (int i = 0; i < sampleCount; i++) {
                            int low = buffer[i * 2] & 0xFF;
                            int high = buffer[i * 2 + 1];
                            short pcm = (short) ((high << 8) | low);
                            samples[i] = pcm / 32768.0f;
                        }
                        if (sampleCount == samples.length) {
                            pushSamples(samples, SAMPLE_RATE, System.currentTimeMillis());
                        }
                    }
                }
            } catch (Exception ignored) {
            } finally {
                stopAudioCapture();
            }
        }, "sound2light-audio-capture");
        audioCaptureThread.setDaemon(true);
        audioCaptureThread.start();
    }

    private static boolean isLinux() {
        return System.getProperty("os.name", "").toLowerCase().contains("linux");
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    private void runLinuxPulseLoopback() {
        String monitorDevice = resolveLinuxDefaultMonitor();
        String[][] candidates = monitorDevice != null
                ? new String[][]{
                        {"pw-record", "--raw", "-P", "{ stream.capture.sink=true }", "--format=s16", "--rate=44100", "--channels=1", "-"},
                        {"parec", "--device=" + monitorDevice, "--format=s16le", "--rate=44100", "--channels=1"},
                        {"parec", "--format=s16le", "--rate=44100", "--channels=1"}
                }
                : new String[][]{
                        {"pw-record", "--raw", "-P", "{ stream.capture.sink=true }", "--format=s16", "--rate=44100", "--channels=1", "-"},
                        {"parec", "--format=s16le", "--rate=44100", "--channels=1"}
                };

        for (String[] cmd : candidates) {
            if (!enabled.get() || Thread.currentThread().isInterrupted()) {
                break;
            }
            Process proc = null;
            try {
                de.exit.jdmx.core.log.AppLogger.info("[S2L-AUDIO] Starte Linux PC-Sound: " + String.join(" ", cmd));
                proc = new ProcessBuilder(cmd).start();
                activeAudioProcess = proc;
                try (var in = proc.getInputStream()) {
                    byte[] buffer = new byte[2048];
                    float[] samples = new float[1024];
                    boolean receivedAny = false;
                    while (enabled.get() && !Thread.currentThread().isInterrupted()) {
                        int read = in.readNBytes(buffer, 0, buffer.length);
                        if (read <= 0) {
                            break;
                        }
                        if (!receivedAny) {
                            receivedAny = true;
                            de.exit.jdmx.core.log.AppLogger.info("[S2L-AUDIO] Erstes PCM-Paket empfangen (" + read + " Bytes)");
                        }
                        int sampleCount = read / 2;
                        for (int i = 0; i < sampleCount; i++) {
                            int low = buffer[i * 2] & 0xFF;
                            int high = buffer[i * 2 + 1];
                            short pcm = (short) ((high << 8) | low);
                            samples[i] = pcm / 32768.0f;
                        }
                        if (sampleCount == samples.length) {
                            pushSamples(samples, SAMPLE_RATE, System.currentTimeMillis());
                        }
                    }
                    if (receivedAny) {
                        return;
                    }
                }
            } catch (Exception e) {
                de.exit.jdmx.core.log.AppLogger.warn("[S2L-AUDIO] Fehlgeschlagen (" + cmd[0] + "): " + e.getMessage());
            } finally {
                if (proc != null) {
                    proc.destroyForcibly();
                }
            }
        }
        stopAudioCapture();
    }

    private static String resolveLinuxDefaultMonitor() {
        try {
            Process p = new ProcessBuilder("pactl", "get-default-sink").start();
            try (var reader = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()))) {
                String sink = reader.readLine();
                if (p.waitFor(1, TimeUnit.SECONDS) && p.exitValue() == 0 && sink != null && !sink.isBlank()) {
                    return sink.trim() + ".monitor";
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private TargetDataLine openTargetLine(AudioFormat format) throws Exception {
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);
        if ("PC-Sound".equals(selectedAudioSource)) {
            for (Mixer.Info mixerInfo : AudioSystem.getMixerInfo()) {
                String lower = mixerInfo.getName().toLowerCase();
                if (lower.contains("stereo") || lower.contains("loopback") || lower.contains("wasapi") || lower.contains("what u hear")) {
                    Mixer mixer = AudioSystem.getMixer(mixerInfo);
                    if (mixer.isLineSupported(info)) {
                        return (TargetDataLine) mixer.getLine(info);
                    }
                }
            }
        } else if (!"Standard".equals(selectedAudioSource)) {
            for (Mixer.Info mixerInfo : AudioSystem.getMixerInfo()) {
                if (mixerInfo.getName().equals(selectedAudioSource)) {
                    Mixer mixer = AudioSystem.getMixer(mixerInfo);
                    if (mixer.isLineSupported(info)) {
                        return (TargetDataLine) mixer.getLine(info);
                    }
                }
            }
        }
        if (AudioSystem.isLineSupported(info)) {
            return (TargetDataLine) AudioSystem.getLine(info);
        }
        return null;
    }

    private void stopAudioCapture() {
        Process proc = activeAudioProcess;
        activeAudioProcess = null;
        if (proc != null) {
            proc.destroyForcibly();
        }
        TargetDataLine line = activeLine;
        activeLine = null;
        if (line != null) {
            try {
                line.stop();
                line.close();
            } catch (Exception ignored) {
            }
        }
        Thread t = audioCaptureThread;
        audioCaptureThread = null;
        if (t != null) {
            t.interrupt();
        }
    }

    private void startDmxLoop() {
        if (dmxTickExecutor != null && !dmxTickExecutor.isShutdown()) {
            return;
        }
        dmxTickExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "sound2light-dmx-loop");
            t.setDaemon(true);
            return t;
        });
        dmxTickExecutor.scheduleAtFixedRate(this::processDmxTick, 0, 25, TimeUnit.MILLISECONDS);
    }

    private void stopDmxLoop() {
        if (dmxTickExecutor != null) {
            dmxTickExecutor.shutdownNow();
            dmxTickExecutor = null;
        }
    }

    private void processDmxTick() {
        if (!enabled.get() || dmxService == null || explorerService == null) {
            return;
        }
        // JDMX Blackout hat absoluten Vorrang vor Sound2Light
        if (dmxService.isBlackoutActive()) {
            return;
        }
        long now = System.nanoTime();
        double dt = (now - lastTickNanos) / 1_000_000_000.0;
        lastTickNanos = now;
        if (dt <= 0.0 || dt > 0.25) {
            dt = 0.025;
        }

        LightingFrame lightingFrame = engine.getCurrentFrame();
        MusicFrame musicFrame = engine.getCurrentMusicFrame();
        if (lightingFrame == null || musicFrame == null) {
            return;
        }

        List<FixtureInstance> fixtures = new ArrayList<>();
        for (var item : explorerService.getItemsInFolder(ProjectExplorerService.FOLDER_DEVICES_ID)) {
            if (item != null && item.getFixtureInstance() != null) {
                fixtures.add(item.getFixtureInstance());
            }
        }
        if (fixtures.isEmpty()) {
            return;
        }

        List<FixtureDescriptor> descriptors = new ArrayList<>(fixtures.size());
        for (int i = 0; i < fixtures.size(); i++) {
            FixtureInstance fi = fixtures.get(i);
            descriptors.add(new FixtureDescriptor(fi.getId(), mapRole(fi), i));
        }

        List<FixtureOutput> outputs = showDirector.direct(lightingFrame, musicFrame, descriptors);
        double speedFactor = 0.5 + musicFrame.overallEnergy() * 1.5;
        advanceMotionPhase(dt, speedFactor);

        List<de.exit.jdmx.core.model.ExplorerItem> groups = getDeviceGroups();
        double dimmerAlpha = Math.min(1.0, dt * 6.0);
        double colorAlpha = Math.min(1.0, dt * 3.5);
        double moveAlpha = Math.min(1.0, dt * 10.0);
        dmxService.setSuppressAutoSend(true);
        try {
            dmxService.runAsSound2Light(() -> {
                for (int i = 0; i < outputs.size() && i < fixtures.size(); i++) {
                    FixtureOutput out = outputs.get(i);
                    FixtureInstance fi = fixtures.get(i);
                    // JDMX-Override hat absoluten Vorrang (auch bei niedrigerem Wert)
                    if (dmxService.isFixtureManuallyOverridden(fi.getId())) {
                        continue;
                    }
                    boolean groupEnabled = isGroupEnabled(fi, groups);
                    de.exit.sound2light.api.GroupProfile profile = resolveGroupProfile(fi, groups);
                    if (!groupEnabled || profile.dimmerMode() == de.exit.sound2light.api.GroupProfile.DimmerMode.OFF) {
                        dmxService.setIntensity(fi, 0.0);
                        dmxService.setColor(fi, javafx.scene.paint.Color.BLACK);
                        dmxService.setStrobe(fi, 0.0);
                        continue;
                    }
                    applyFixtureOutput(fi, i, lightingFrame, out, profile, dimmerAlpha, colorAlpha, moveAlpha);
                }
            });
        } finally {
            dmxService.setSuppressAutoSend(false);
        }
    }

    private boolean isGroupEnabled(
            FixtureInstance fi,
            List<de.exit.jdmx.core.model.ExplorerItem> groups
    ) {
        for (var group : groups) {
            if (group != null && group.getMemberFixtureIds().contains(fi.getId())) {
                return group.isSound2LightEnabled();
            }
        }
        return true;
    }

    private de.exit.sound2light.api.GroupProfile resolveGroupProfile(
            FixtureInstance fi,
            List<de.exit.jdmx.core.model.ExplorerItem> groups
    ) {
        for (var group : groups) {
            if (group != null && group.getMemberFixtureIds().contains(fi.getId())) {
                return group.getSound2LightProfile();
            }
        }
        return de.exit.sound2light.api.GroupProfile.defaultPrimary();
    }

    private FixtureRole mapRole(FixtureInstance fi) {
        String qxfType = fi.getDefinition() != null && fi.getDefinition().getType() != null
                ? fi.getDefinition().getType().name().toLowerCase()
                : "";
        if (qxfType.contains("moving") || qxfType.contains("head") || qxfType.contains("scanner")) {
            return FixtureRole.MOVING_HEAD;
        }
        if (qxfType.contains("bar") || qxfType.contains("strip")) {
            return FixtureRole.BAR;
        }
        if (qxfType.contains("spot")) {
            return FixtureRole.SPOT;
        }
        if (qxfType.contains("color") || qxfType.contains("par") || qxfType.contains("wash")) {
            return FixtureRole.PAR_WASH;
        }
        if (fi.getActiveMode() != null && fi.getActiveMode().getChannels() != null) {
            for (var ch : fi.getActiveMode().getChannels()) {
                String chStr = ch.toString().toUpperCase();
                if (chStr.contains("PAN") || chStr.contains("TILT")) {
                    return FixtureRole.MOVING_HEAD;
                }
            }
        }
        String model = fi.getDefinition() != null && fi.getDefinition().getModel() != null
                ? fi.getDefinition().getModel()
                : "";
        String name = (fi.getName() + " " + model).toLowerCase();
        if (name.contains("moving") || name.contains("head") || name.contains("beam")) {
            return FixtureRole.MOVING_HEAD;
        }
        if (name.contains("bar") || name.contains("strip")) {
            return FixtureRole.BAR;
        }
        if (name.contains("spot")) {
            return FixtureRole.SPOT;
        }
        return FixtureRole.PAR_WASH;
    }

    private void applyFixtureOutput(
            FixtureInstance fi,
            int fixtureIdx,
            LightingFrame lightingFrame,
            FixtureOutput out,
            de.exit.sound2light.api.GroupProfile profile,
            double dimmerAlpha,
            double colorAlpha,
            double moveAlpha
    ) {
        double[] state = smoothedFixtureState.computeIfAbsent(fi.getId(), k -> new double[]{0, 0, 0, 0, 128, 128});
        int baseColorIndex = lightingFrame != null ? lightingFrame.colorIndex() : out.colorIndex();
        int colorOffset = switch (profile.colorRole()) {
            case ACCENT -> 3;
            case MIXED -> (fixtureIdx % 2 == 0) ? 0 : 3;
            default -> 0;
        };
        int[] rgb = COLOR_PALETTE[Math.floorMod(baseColorIndex + colorOffset, COLOR_PALETTE.length)];

        double dimmerFactor = switch (profile.dimmerMode()) {
            case OFF -> 0.0;
            case BEAT_PULSE -> isBeatActive() ? 1.0 : 0.25;
            case SPLIT -> ((fixtureIdx % 2 == 0) == isBeatActive()) ? 1.0 : 0.2;
            default -> 1.0;
        };
        double targetDimmer = Math.max(0.0, Math.min(255.0, out.dimmer() * dimmerFactor * 255.0));
        state[0] = lerp(state[0], targetDimmer, dimmerAlpha);
        state[1] = lerp(state[1], rgb[0], colorAlpha);
        state[2] = lerp(state[2], rgb[1], colorAlpha);
        state[3] = lerp(state[3], rgb[2], colorAlpha);

        double phase = motionPhase + out.phaseOffset() + profile.phaseOffsetRad();
        double targetPan = computePanTarget(out.movement(), phase, profile.invertPan());
        double targetTilt = computeTiltTarget(out.movement(), phase, profile.invertTilt());
        state[4] = lerp(state[4], targetPan, moveAlpha);
        state[5] = lerp(state[5], targetTilt, moveAlpha);

        int strobeDmx = applyStrobeProfile(out.strobe(), profile.allowStrobe());
        double dimScale = Math.max(0.0, Math.min(1.0, state[0] / 255.0));
        // Erst Intensity setzen, dann Farbe bereits mit dimScale skaliert setzen (verhindert 255<->0 Flackern bei Fixtures ohne eigenen Dimmer-Kanal)
        dmxService.setIntensity(fi, dimScale);
        dmxService.setColor(fi, javafx.scene.paint.Color.rgb(
                (int) Math.round(state[1] * dimScale),
                (int) Math.round(state[2] * dimScale),
                (int) Math.round(state[3] * dimScale)));
        dmxService.setPosition(fi,
                Math.max(0.0, Math.min(1.0, state[4] / 255.0)),
                Math.max(0.0, Math.min(1.0, state[5] / 255.0)));
        dmxService.setStrobe(fi, strobeDmx > 0 ? 15.0 : 0.0);
    }

    /**
     * Berechnet den Pan-DMX-Zielwert (0..255) über {@link MotionRange#stageDefault()}.
     *
     * @param pattern das Bewegungsmuster (bei {@code null} wird {@link MovementPattern#STATIC} verwendet)
     * @param phase   aktuelle Bewegungsphase in Radiant
     * @param invert  {@code true}, um die Bewegung zu invertieren
     * @return Pan-DMX-Wert (0..255)
     */
    static double computePanTarget(MovementPattern pattern, double phase, boolean invert) {
        MovementPattern safe = pattern != null ? pattern : MovementPattern.STATIC;
        return MotionRange.stageDefault().computePanByte(phase, safe, 1.0, invert);
    }

    /**
     * Berechnet den Tilt-DMX-Zielwert (0..255) über {@link MotionRange#stageDefault()}.
     *
     * @param pattern das Bewegungsmuster (bei {@code null} wird {@link MovementPattern#STATIC} verwendet)
     * @param phase   aktuelle Bewegungsphase in Radiant
     * @param invert  {@code true}, um die Bewegung zu invertieren
     * @return Tilt-DMX-Wert (0..255)
     */
    static double computeTiltTarget(MovementPattern pattern, double phase, boolean invert) {
        MovementPattern safe = pattern != null ? pattern : MovementPattern.STATIC;
        return MotionRange.stageDefault().computeTiltByte(phase, safe, 1.0, invert);
    }
}
