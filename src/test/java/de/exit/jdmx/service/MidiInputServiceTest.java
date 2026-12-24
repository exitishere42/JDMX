package de.exit.jdmx.service;

import de.exit.jdmx.core.model.MatrixTargetType;
import de.exit.jdmx.core.model.MatrixTriggerMode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import javax.sound.midi.ShortMessage;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-Tests für den {@link MidiInputService} (MIDI Learn und Hold-Trigger).
 */
class MidiInputServiceTest {

    private MatrixService matrixService;
    private MidiInputService midiInputService;

    @BeforeEach
    void setUp() {
        DmxService dmxService = Mockito.mock(DmxService.class);
        SceneService sceneService = Mockito.mock(SceneService.class);
        ChaserService chaserService = Mockito.mock(ChaserService.class);
        matrixService = Mockito.spy(new MatrixService(dmxService, sceneService, chaserService));
        matrixService.assignTarget(0, MatrixTargetType.SCENE, "scene-1", "Test");
        matrixService.setTriggerMode(0, MatrixTriggerMode.FLASH);
        midiInputService = new MidiInputService(matrixService);
    }

    @Test
    @DisplayName("MIDI Learn speichert das erste eingehende Note-On Signal und ruft Callback auf")
    void testMidiLearnNoteOn() {
        AtomicReference<MidiInputService.MidiBinding> learned = new AtomicReference<>();
        midiInputService.startLearn(0, learned::set);

        midiInputService.processShortMessage(ShortMessage.NOTE_ON, 0, 36, 127);

        assertThat(learned.get()).isNotNull();
        assertThat(learned.get().channel()).isEqualTo(0);
        assertThat(learned.get().data1()).isEqualTo(36);
        assertThat(midiInputService.isLearning()).isFalse();
        assertThat(midiInputService.getBindingForButton(0)).contains(learned.get());
    }

    @Test
    @DisplayName("Gelernte MIDI-Note aktiviert Button bei Note On und deaktiviert bei Note Off (Hold)")
    void testMidiHoldNoteOnAndOff() {
        midiInputService.startLearn(0, b -> {});
        midiInputService.processShortMessage(ShortMessage.NOTE_ON, 0, 36, 127);

        // Drücken (Note On)
        midiInputService.processShortMessage(ShortMessage.NOTE_ON, 0, 36, 100);
        Mockito.verify(matrixService).pressButton(0);

        // Loslassen (Note Off)
        midiInputService.processShortMessage(ShortMessage.NOTE_OFF, 0, 36, 0);
        Mockito.verify(matrixService).releaseButton(0);

        // Loslassen via Note On Velocity 0
        midiInputService.processShortMessage(ShortMessage.NOTE_ON, 0, 36, 100);
        midiInputService.processShortMessage(ShortMessage.NOTE_ON, 0, 36, 0);
        Mockito.verify(matrixService, Mockito.times(2)).pressButton(0);
        Mockito.verify(matrixService, Mockito.times(2)).releaseButton(0);
    }

    @Test
    @DisplayName("Gelernte MIDI-CC aktiviert Button bei >= 64 und deaktiviert bei < 64 (Hold)")
    void testMidiHoldControlChange() {
        midiInputService.startLearn(0, b -> {});
        midiInputService.processShortMessage(ShortMessage.CONTROL_CHANGE, 1, 64, 127);

        midiInputService.processShortMessage(ShortMessage.CONTROL_CHANGE, 1, 64, 127);
        Mockito.verify(matrixService).pressButton(0);

        midiInputService.processShortMessage(ShortMessage.CONTROL_CHANGE, 1, 64, 0);
        Mockito.verify(matrixService).releaseButton(0);
    }

    @Test
    @DisplayName("Sollte eingehende MIDI-Signale an registrierte Signal-Listener weiterleiten")
    void testSignalListenerNotification() {
        java.util.List<String> events = new java.util.ArrayList<>();
        midiInputService.addSignalListener(events::add);

        midiInputService.processShortMessage(ShortMessage.CONTROL_CHANGE, 0, 7, 127);
        midiInputService.processShortMessage(ShortMessage.NOTE_ON, 0, 60, 100);
        midiInputService.processShortMessage(ShortMessage.NOTE_OFF, 0, 60, 0);

        assertThat(events).containsExactly(
                "CC 7: 127",
                "Note 60 On (100)",
                "Note 60 Off"
        );
    }

    @Test
    @DisplayName("MIDI-CC-Wert 0..127 wird für Fader/Encoder proportional auf 0..255 gemappt")
    void testMidiControlChangeMapsTo0To255() {
        AtomicReference<Integer> receivedSlot = new AtomicReference<>();
        AtomicReference<Integer> receivedVal = new AtomicReference<>();
        midiInputService.setOnControlValueChanged((slot, val) -> {
            receivedSlot.set(slot);
            receivedVal.set(val);
        });

        midiInputService.startLearn(5, b -> {});
        midiInputService.processShortMessage(ShortMessage.CONTROL_CHANGE, 0, 10, 127);

        midiInputService.processShortMessage(ShortMessage.CONTROL_CHANGE, 0, 10, 127);
        assertThat(receivedSlot.get()).isEqualTo(5);
        assertThat(receivedVal.get()).isEqualTo(255);

        midiInputService.processShortMessage(ShortMessage.CONTROL_CHANGE, 0, 10, 0);
        assertThat(receivedVal.get()).isEqualTo(0);
    }

    @Test
    @DisplayName("Invertierter MIDI-CC-Slider mappt 127 auf 0 und 0 auf 255")
    void testInvertedMidiControlChangeMaps127To0And0To255() {
        AtomicReference<Integer> receivedSlot = new AtomicReference<>();
        AtomicReference<Integer> receivedVal = new AtomicReference<>();
        midiInputService.setOnControlValueChanged((slot, val) -> {
            receivedSlot.set(slot);
            receivedVal.set(val);
        });

        midiInputService.startLearn(5, b -> {});
        midiInputService.processShortMessage(ShortMessage.CONTROL_CHANGE, 0, 10, 127);

        assertThat(midiInputService.isButtonInverted(5)).isFalse();
        midiInputService.setButtonInverted(5, true);
        assertThat(midiInputService.isButtonInverted(5)).isTrue();

        midiInputService.processShortMessage(ShortMessage.CONTROL_CHANGE, 0, 10, 127);
        assertThat(receivedSlot.get()).isEqualTo(5);
        assertThat(receivedVal.get()).isEqualTo(0);
        Mockito.verify(matrixService).releaseButton(5);

        midiInputService.processShortMessage(ShortMessage.CONTROL_CHANGE, 0, 10, 0);
        assertThat(receivedVal.get()).isEqualTo(255);
        Mockito.verify(matrixService).pressButton(5);

        // Zurück auf normal schalten
        assertThat(midiInputService.toggleButtonInverted(5)).isFalse();
        midiInputService.processShortMessage(ShortMessage.CONTROL_CHANGE, 0, 10, 127);
        assertThat(receivedVal.get()).isEqualTo(255);
    }

    @Test
    @DisplayName("Motor-Fader sendet MIDI-CC-Wert zurück ans Pult, wenn aktiviert")
    void testMotorFaderSendsMidiOutputWhenEnabled() {
        javax.sound.midi.Receiver mockReceiver = Mockito.mock(javax.sound.midi.Receiver.class);
        midiInputService.addOutputReceiver(mockReceiver);

        midiInputService.startLearn(5, b -> {});
        midiInputService.processShortMessage(ShortMessage.CONTROL_CHANGE, 0, 10, 127);

        // Standardmäßig aus -> kein Output
        midiInputService.sendMotorFaderValue(5, 255);
        Mockito.verifyNoInteractions(mockReceiver);

        // Motor-Fader aktivieren -> sendet CC 10 mit 127
        midiInputService.setMotorFaderEnabled(5, true);
        assertThat(midiInputService.isMotorFaderEnabled(5)).isTrue();

        midiInputService.sendMotorFaderValue(5, 255);
        Mockito.verify(mockReceiver).send(Mockito.argThat(msg ->
                msg instanceof ShortMessage sm
                        && sm.getCommand() == ShortMessage.CONTROL_CHANGE
                        && sm.getChannel() == 0
                        && sm.getData1() == 10
                        && sm.getData2() == 127), Mockito.eq(-1L));
    }

    @Test
    @DisplayName("Kontinuierlicher Fader/Encoder skaliert MIDI CC 0..127 live auf 0..255 ohne pressButton/releaseButton auszulösen")
    void testContinuousControlScales0To127LiveWithoutButtonPress() {
        java.util.concurrent.atomic.AtomicInteger receivedVal = new java.util.concurrent.atomic.AtomicInteger(-1);
        midiInputService.setOnControlValueChanged((slot, val) -> receivedVal.set(val));
        midiInputService.setContinuousControlSlot(5, true);

        midiInputService.startLearn(5, b -> {});
        midiInputService.processShortMessage(ShortMessage.CONTROL_CHANGE, 0, 10, 127);

        midiInputService.processShortMessage(ShortMessage.CONTROL_CHANGE, 0, 10, 0);
        assertThat(receivedVal.get()).isEqualTo(0);

        midiInputService.processShortMessage(ShortMessage.CONTROL_CHANGE, 0, 10, 64);
        assertThat(receivedVal.get()).isEqualTo(129);

        midiInputService.processShortMessage(ShortMessage.CONTROL_CHANGE, 0, 10, 127);
        assertThat(receivedVal.get()).isEqualTo(255);

        Mockito.verify(matrixService, Mockito.never()).pressButton(Mockito.anyInt());
        Mockito.verify(matrixService, Mockito.never()).releaseButton(Mockito.anyInt());
    }

    @Test
    @DisplayName("restoreBinding und clearAllBindings stellen MIDI-Mappings und Invertierung korrekt wieder her bzw. löschen sie")
    void testRestoreAndClearBindings() {
        MidiInputService.MidiBinding binding = new MidiInputService.MidiBinding(true, 2, 14);
        midiInputService.restoreBinding(7, binding, true);

        assertThat(midiInputService.getBindingForButton(7)).contains(binding);
        assertThat(midiInputService.isButtonInverted(7)).isTrue();

        midiInputService.clearAllBindings();

        assertThat(midiInputService.getBindingForButton(7)).isEmpty();
        assertThat(midiInputService.isButtonInverted(7)).isFalse();
    }

    @Test
    @DisplayName("moveSlotBinding überträgt Binding, Invertierung, Motor-Fader und Control-Typ auf den neuen Slot")
    void testMoveSlotBinding() {
        midiInputService.startLearn(5, b -> {});
        midiInputService.processShortMessage(ShortMessage.CONTROL_CHANGE, 0, 10, 127);
        midiInputService.toggleButtonInverted(5);
        midiInputService.setMotorFaderEnabled(5, true);
        midiInputService.setContinuousControlSlot(5, true);

        midiInputService.moveSlotBinding(5, 12);

        assertThat(midiInputService.isButtonInverted(5)).isFalse();
        assertThat(midiInputService.isButtonInverted(12)).isTrue();
        assertThat(midiInputService.isMotorFaderEnabled(5)).isFalse();
        assertThat(midiInputService.isMotorFaderEnabled(12)).isTrue();

        java.util.concurrent.atomic.AtomicInteger receivedSlot = new java.util.concurrent.atomic.AtomicInteger(-1);
        midiInputService.setOnControlValueChanged((slot, val) -> receivedSlot.set(slot));
        midiInputService.processShortMessage(ShortMessage.CONTROL_CHANGE, 0, 10, 64);
        assertThat(receivedSlot.get()).isEqualTo(12);
    }
}
