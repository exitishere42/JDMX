package de.exit.jdmx.service;

import de.exit.jdmx.core.log.AppLogger;

import javax.sound.midi.MidiDevice;
import javax.sound.midi.MidiMessage;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.Receiver;
import javax.sound.midi.ShortMessage;
import javax.sound.midi.Transmitter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Verwaltet den MIDI-Eingang für die Button Matrix (MIDI Learn und Hold-Trigger).
 * <p>
 * Öffnet verfügbare MIDI-Eingangsgeräte über {@code javax.sound.midi}, lernt auf Wunsch
 * eingehende Note-On- oder Control-Change-Signale für einen Matrix-Button und steuert
 * im Live-Betrieb die Hold-Funktion (Drücken = {@code pressButton}, Loslassen = {@code releaseButton}).
 * </p>
 */
public class MidiInputService {

    /**
     * Eindeutige Kennung eines gelernten MIDI-Steuerelements.
     *
     * @param isControlChange {@code true} bei Control Change (CC), {@code false} bei Note On/Off
     * @param channel         MIDI-Kanal (0-15)
     * @param data1           Noten-Nummer oder CC-Nummer (0-127)
     */
    public record MidiBinding(boolean isControlChange, int channel, int data1) {
    }

    private final MatrixService matrixService;
    private final Map<MidiBinding, Integer> bindingToButton = new ConcurrentHashMap<>();
    private final Map<Integer, MidiBinding> buttonToBinding = new ConcurrentHashMap<>();
    private final Map<Integer, Long> lastMidiInputTimestamp = new ConcurrentHashMap<>();
    private final Map<Integer, Integer> lastSentMotorValue = new ConcurrentHashMap<>();
    private final Set<Integer> invertedButtons = ConcurrentHashMap.newKeySet();
    private final List<MidiDevice> openedInputDevices = new ArrayList<>();
    private final List<MidiDevice> openedOutputDevices = new ArrayList<>();
    private final List<Receiver> outputReceivers = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final Set<Integer> motorFaderSlots = ConcurrentHashMap.newKeySet();
    private final List<Consumer<String>> signalListeners = new java.util.concurrent.CopyOnWriteArrayList<>();

    private volatile Integer learningButtonIndex = null;
    private volatile Consumer<MidiBinding> learnCallback = null;
    private volatile BiConsumer<Integer, Integer> onControlValueChanged = null;

    /**
     * Erstellt einen neuen {@link MidiInputService}.
     *
     * @param matrixService der {@link MatrixService} für Button-Aktionen (darf nicht {@code null} sein)
     */
    public MidiInputService(MatrixService matrixService) {
        this.matrixService = Objects.requireNonNull(matrixService, "matrixService darf nicht null sein");
    }

    /**
     * Öffnet alle verfügbaren MIDI-Eingangsgeräte und registriert den Receiver.
     */
    public synchronized void startListening() {
        refreshDevices();
    }

    /**
     * Sucht nach neuen, noch nicht geöffneten MIDI-Eingangsgeräten und hängt den Receiver an.
     */
    public synchronized void refreshDevices() {
        try {
            MidiDevice.Info[] infos = MidiSystem.getMidiDeviceInfo();
            for (MidiDevice.Info info : infos) {
                try {
                    MidiDevice device = MidiSystem.getMidiDevice(info);
                    if (device.getMaxTransmitters() != 0 && !openedInputDevices.contains(device)) {
                        if (!device.isOpen()) {
                            device.open();
                        }
                        Transmitter transmitter = device.getTransmitter();
                        transmitter.setReceiver(new Receiver() {
                            @Override
                            public void send(MidiMessage message, long timeStamp) {
                                if (message instanceof ShortMessage sm) {
                                    processShortMessage(sm.getCommand(), sm.getChannel(), sm.getData1(), sm.getData2());
                                }
                            }

                            @Override
                            public void close() {
                                // Keine Aktion nötig
                            }
                        });
                        openedInputDevices.add(device);
                        AppLogger.info("[MIDI] Eingang geöffnet: " + info.getName());
                    }
                    if (device.getMaxReceivers() != 0 && !openedOutputDevices.contains(device)) {
                        if (!device.isOpen()) {
                            device.open();
                        }
                        outputReceivers.add(device.getReceiver());
                        openedOutputDevices.add(device);
                        AppLogger.info("[MIDI] Ausgang geöffnet: " + info.getName());
                    }
                } catch (Exception ex) {
                    AppLogger.warn("[MIDI] Gerät konnte nicht geöffnet werden (" + info.getName() + "): " + ex.getMessage());
                }
            }
        } catch (Exception ex) {
            AppLogger.warn("[MIDI] MIDI-Subsystem nicht verfügbar: " + ex.getMessage());
        }
    }

    /**
     * Schließt alle geöffneten MIDI-Eingangsgeräte.
     */
    public synchronized void stopListening() {
        for (MidiDevice device : openedInputDevices) {
            try {
                if (device.isOpen()) {
                    device.close();
                }
            } catch (Exception ignored) {
            }
        }
        for (MidiDevice device : openedOutputDevices) {
            try {
                if (device.isOpen()) {
                    device.close();
                }
            } catch (Exception ignored) {
            }
        }
        openedInputDevices.clear();
        openedOutputDevices.clear();
        outputReceivers.clear();
    }

    /**
     * Startet den MIDI-Learn-Modus für einen bestimmten Matrix-Button.
     *
     * @param buttonIndex der Index des Matrix-Buttons
     * @param onLearned   Callback, sobald ein MIDI-Signal gelernt wurde
     */
    public synchronized void startLearn(int buttonIndex, Consumer<MidiBinding> onLearned) {
        refreshDevices();
        this.learningButtonIndex = buttonIndex;
        this.learnCallback = onLearned;
        AppLogger.info("[MIDI-LEARN] Warte auf MIDI-Signal für Button " + buttonIndex);
    }

    /**
     * Bricht einen aktiven MIDI-Learn-Vorgang ab.
     */
    public synchronized void cancelLearn() {
        this.learningButtonIndex = null;
        this.learnCallback = null;
    }

    /**
     * Gibt an, ob aktuell ein MIDI-Learn-Vorgang läuft.
     *
     * @return {@code true}, wenn MIDI Learn aktiv ist
     */
    public boolean isLearning() {
        return learningButtonIndex != null;
    }

    /** Menge der Matrix-Slots, die kontinuierliche Fader/Encoder sind (keine digitale Button-Hold-Auslösung bei CC). */
    private final Set<Integer> continuousControlSlots = ConcurrentHashMap.newKeySet();

    /**
     * Markiert einen Matrix-Slot als kontinuierliches Control (Fader oder Encoder) oder als normalen Button.
     *
     * @param slotIndex  der Matrix-Slot-Index
     * @param continuous {@code true} für Fader/Encoder, {@code false} für normale Buttons
     */
    public void setContinuousControlSlot(int slotIndex, boolean continuous) {
        if (continuous) {
            continuousControlSlots.add(slotIndex);
        } else {
            continuousControlSlots.remove(slotIndex);
        }
    }

    /**
     * Überträgt ein MIDI-Binding inklusive Invertierung, Motor-Fader-Status und Control-Typ
     * sauber von einem Matrix-Slot auf einen anderen (beim Verschieben per Strg+Drag).
     *
     * @param fromSlot bisheriger Slot-Index
     * @param toSlot   neuer Slot-Index
     */
    public void moveSlotBinding(int fromSlot, int toSlot) {
        if (fromSlot == toSlot) {
            return;
        }
        MidiBinding binding = buttonToBinding.remove(fromSlot);
        if (binding != null) {
            bindingToButton.put(binding, toSlot);
            buttonToBinding.put(toSlot, binding);
        }
        if (invertedButtons.remove(fromSlot)) {
            invertedButtons.add(toSlot);
        }
        if (motorFaderSlots.remove(fromSlot)) {
            motorFaderSlots.add(toSlot);
        }
        if (continuousControlSlots.remove(fromSlot)) {
            continuousControlSlots.add(toSlot);
        }
        Integer lastMotor = lastSentMotorValue.remove(fromSlot);
        if (lastMotor != null) {
            lastSentMotorValue.put(toSlot, lastMotor);
        }
        Long lastTs = lastMidiInputTimestamp.remove(fromSlot);
        if (lastTs != null) {
            lastMidiInputTimestamp.put(toSlot, lastTs);
        }
    }

    /**
     * Registriert einen Callback für kontinuierliche MIDI-CC-Werte ({@code 0..255}) auf Fadern/Encodern.
     *
     * @param listener Callback mit {@code (slotIndex, value0To255)}
     */
    public void setOnControlValueChanged(BiConsumer<Integer, Integer> listener) {
        this.onControlValueChanged = listener;
    }

    /**
     * Fügt einen MIDI-Ausgangs-Receiver für Motor-Fader-Feedback hinzu (z. B. für Tests).
     *
     * @param receiver der {@link Receiver}
     */
    public void addOutputReceiver(Receiver receiver) {
        if (receiver != null) {
            outputReceivers.add(receiver);
        }
    }

    /**
     * Aktiviert oder deaktiviert das Motor-Fader-Feedback für einen Slot.
     *
     * @param slotIndex der Slot-Index
     * @param enabled   {@code true}, wenn JDMX-Fader-Bewegungen ans Pult zurückgesendet werden sollen
     */
    public void setMotorFaderEnabled(int slotIndex, boolean enabled) {
        if (enabled) {
            motorFaderSlots.add(slotIndex);
        } else {
            motorFaderSlots.remove(slotIndex);
        }
    }

    /**
     * Prüft, ob Motor-Fader-Feedback für den Slot aktiviert ist.
     *
     * @param slotIndex der Slot-Index
     * @return {@code true}, wenn aktiviert
     */
    public boolean isMotorFaderEnabled(int slotIndex) {
        return motorFaderSlots.contains(slotIndex);
    }

    /**
     * Sendet den aktuellen virtuellen Fader-Wert ({@code 0..255}) als MIDI-CC ({@code 0..127})
     * an alle geöffneten MIDI-Ausgänge, sofern Motor-Fader für diesen Slot aktiviert ist.
     *
     * @param slotIndex   der Slot-Index
     * @param value0To255 der Fader-Wert ({@code 0..255})
     */
    public void sendMotorFaderValue(int slotIndex, int value0To255) {
        if (!motorFaderSlots.contains(slotIndex) || outputReceivers.isEmpty()) {
            return;
        }
        // Schutz gegen Motor-Kampf: Wenn der Nutzer den Fader gerade physisch am Pult bewegt (< 250 ms), nichts zurücksenden
        Long lastInput = lastMidiInputTimestamp.get(slotIndex);
        if (lastInput != null && (System.currentTimeMillis() - lastInput) < 250L) {
            return;
        }
        MidiBinding binding = buttonToBinding.get(slotIndex);
        if (binding == null) {
            return;
        }
        int clamped = Math.max(0, Math.min(255, value0To255));
        int midiVal = (int) Math.round((clamped / 255.0) * 127.0);

        // Endpunkt- & Duplikat-Schutz: Denselben MIDI-Wert nicht wiederholt senden
        Integer lastSent = lastSentMotorValue.get(slotIndex);
        if (lastSent != null && lastSent == midiVal) {
            return;
        }
        lastSentMotorValue.put(slotIndex, midiVal);
        try {
            ShortMessage msg = new ShortMessage();
            int cmd = binding.isControlChange() ? ShortMessage.CONTROL_CHANGE : ShortMessage.NOTE_ON;
            msg.setMessage(cmd, binding.channel(), binding.data1(), midiVal);
            for (Receiver receiver : outputReceivers) {
                try {
                    receiver.send(msg, -1L);
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ex) {
            AppLogger.warn("[MIDI] Motor-Fader-Ausgabe fehlgeschlagen: " + ex.getMessage());
        }
    }

    /**
     * Liefert das gelernte MIDI-Binding für einen Button.
     *
     * @param buttonIndex der Button-Index
     * @return Optional mit {@link MidiBinding}
     */
    public Optional<MidiBinding> getBindingForButton(int buttonIndex) {
        return Optional.ofNullable(buttonToBinding.get(buttonIndex));
    }

    /**
     * Gibt an, ob die MIDI-CC-Steuerung für diesen Button/Fader/Encoder invertiert ist.
     *
     * @param buttonIndex der Slot-/Button-Index
     * @return {@code true}, wenn {@code 127 -> 0} und {@code 0 -> 255} gemappt wird
     */
    public boolean isButtonInverted(int buttonIndex) {
        return invertedButtons.contains(buttonIndex);
    }

    /**
     * Aktiviert oder deaktiviert die MIDI-CC-Invertierung für einen Button/Fader/Encoder.
     *
     * @param buttonIndex der Slot-/Button-Index
     * @param inverted    {@code true} für invertiertes Mapping ({@code 127 -> 0})
     */
    public void setButtonInverted(int buttonIndex, boolean inverted) {
        if (inverted) {
            invertedButtons.add(buttonIndex);
        } else {
            invertedButtons.remove(buttonIndex);
        }
    }

    /**
     * Schaltet die MIDI-CC-Invertierung für einen Button/Fader/Encoder um.
     *
     * @param buttonIndex der Slot-/Button-Index
     * @return neuer Invertierungszustand nach dem Umschalten
     */
    public boolean toggleButtonInverted(int buttonIndex) {
        boolean next = !isButtonInverted(buttonIndex);
        setButtonInverted(buttonIndex, next);
        return next;
    }

    /**
     * Stellt ein gespeichertes MIDI-Binding samt Invertierungsstatus für einen Slot wieder her.
     *
     * @param buttonIndex der Slot-/Button-Index
     * @param binding     das wiederherzustellende {@link MidiBinding}
     * @param inverted    {@code true}, wenn die MIDI-CC-Steuerung invertiert ist
     */
    public synchronized void restoreBinding(int buttonIndex, MidiBinding binding, boolean inverted) {
        if (binding == null) {
            return;
        }
        MidiBinding previousForButton = buttonToBinding.remove(buttonIndex);
        if (previousForButton != null) {
            bindingToButton.remove(previousForButton);
        }
        Integer previousForBinding = bindingToButton.remove(binding);
        if (previousForBinding != null) {
            buttonToBinding.remove(previousForBinding);
        }
        bindingToButton.put(binding, buttonIndex);
        buttonToBinding.put(buttonIndex, binding);
        setButtonInverted(buttonIndex, inverted);
    }

    /**
     * Entfernt alle gelernten MIDI-Bindings und Invertierungs-Flags (z. B. vor dem Laden eines Projekts).
     */
    public synchronized void clearAllBindings() {
        bindingToButton.clear();
        buttonToBinding.clear();
        invertedButtons.clear();
        motorFaderSlots.clear();
        lastSentMotorValue.clear();
    }

    /**
     * Registriert einen Listener für eingehende MIDI-Signale (z. B. für die Live-Monitor-Anzeige).
     *
     * @param listener Consumer, der den formatierten Event-Text erhält (z. B. "CC 7: 127")
     */
    public void addSignalListener(Consumer<String> listener) {
        if (listener != null) {
            signalListeners.add(listener);
        }
    }

    /**
     * Entfernt einen zuvor registrierten Signal-Listener.
     *
     * @param listener der zu entfernende Listener
     */
    public void removeSignalListener(Consumer<String> listener) {
        signalListeners.remove(listener);
    }

    /**
     * Verarbeitet eine eingehende MIDI-ShortMessage (Note On/Off oder Control Change).
     *
     * @param command MIDI-Command (z. B. {@link ShortMessage#NOTE_ON})
     * @param channel MIDI-Kanal (0-15)
     * @param data1   Note- oder CC-Nummer
     * @param data2   Velocity oder CC-Wert
     */
    public void processShortMessage(int command, int channel, int data1, int data2) {
        boolean isNoteOn = command == ShortMessage.NOTE_ON && data2 > 0;
        boolean isNoteOff = command == ShortMessage.NOTE_OFF || (command == ShortMessage.NOTE_ON && data2 == 0);
        boolean isCc = command == ShortMessage.CONTROL_CHANGE;

        if (!isNoteOn && !isNoteOff && !isCc) {
            return;
        }

        if (!signalListeners.isEmpty()) {
            String eventText;
            if (isCc) {
                eventText = "CC " + data1 + ": " + data2;
            } else if (isNoteOn) {
                eventText = "Note " + data1 + " On (" + data2 + ")";
            } else {
                eventText = "Note " + data1 + " Off";
            }
            for (Consumer<String> listener : signalListeners) {
                listener.accept(eventText);
            }
        }

        // 1. MIDI Learn aktiv?
        Integer targetButton = this.learningButtonIndex;
        if (targetButton != null && (isNoteOn || (isCc && data2 >= 64))) {
            MidiBinding binding = new MidiBinding(isCc, channel, data1);
            synchronized (this) {
                if (this.learningButtonIndex != null) {
                    MidiBinding oldBinding = buttonToBinding.put(targetButton, binding);
                    if (oldBinding != null) {
                        bindingToButton.remove(oldBinding);
                    }
                    bindingToButton.put(binding, targetButton);
                    Consumer<MidiBinding> cb = this.learnCallback;
                    this.learningButtonIndex = null;
                    this.learnCallback = null;
                    AppLogger.info("[MIDI-LEARN] Button " + targetButton + " gelernt: " + binding);
                    if (cb != null) {
                        cb.accept(binding);
                    }
                }
            }
            return;
        }

        // 2. Live-Betrieb: Hold-Funktion + kontinuierliche Fader/Encoder-CC-Werte (0..255)
        MidiBinding key = new MidiBinding(isCc, channel, data1);
        Integer mappedButton = bindingToButton.get(key);
        if (mappedButton != null) {
            int effectiveData2 = (isCc && invertedButtons.contains(mappedButton))
                    ? (127 - Math.max(0, Math.min(127, data2)))
                    : data2;
            if (isCc) {
                lastMidiInputTimestamp.put(mappedButton, System.currentTimeMillis());
                lastSentMotorValue.put(mappedButton, effectiveData2);
                BiConsumer<Integer, Integer> cb = this.onControlValueChanged;
                if (cb != null) {
                    int scaled = (int) Math.round((effectiveData2 / 127.0) * 255.0);
                    cb.accept(mappedButton, Math.max(0, Math.min(255, scaled)));
                }
            }
            if (isCc && continuousControlSlots.contains(mappedButton)) {
                return;
            }
            if (isNoteOn || (isCc && effectiveData2 >= 64)) {
                matrixService.pressButton(mappedButton);
            } else if (isNoteOff || (isCc && effectiveData2 < 64)) {
                matrixService.releaseButton(mappedButton);
            }
        }
    }
}
