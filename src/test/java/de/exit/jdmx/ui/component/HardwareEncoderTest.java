package de.exit.jdmx.ui.component;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Unit-Tests für {@link HardwareEncoder} (0–255 Wertbindung, 270°-Winkel und Drag-Steuerung).
 */
class HardwareEncoderTest {

    @BeforeAll
    static void initJavaFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Toolkit bereits aktiv
        }
    }

    @Test
    @DisplayName("Sollte Werte auf 0..255 begrenzen und Callbacks auslösen")
    void shouldClampValuesAndNotify() {
        HardwareEncoder encoder = new HardwareEncoder();
        AtomicInteger latest = new AtomicInteger(-1);
        encoder.setOnValueChanged(latest::set);

        assertThat(encoder.getValue()).isEqualTo(0);

        encoder.setValue(128);
        assertThat(encoder.getValue()).isEqualTo(128);
        assertThat(latest.get()).isEqualTo(128);

        encoder.setValue(255);
        assertThat(encoder.getValue()).isEqualTo(255);

        encoder.setValue(500);
        assertThat(encoder.getValue()).isEqualTo(255);

        encoder.setValue(-10);
        assertThat(encoder.getValue()).isEqualTo(0);
    }

    @Test
    @DisplayName("Sollte 0..255 exakt auf den 270-Grad-Sweep des Encoders abbilden")
    void shouldMapValueTo270DegreeArcAndPointerAngle() {
        HardwareEncoder encoder = new HardwareEncoder();
        encoder.setPrefSize(96, 96);

        StackPane root = new StackPane(encoder);
        new Scene(root, 140, 140);
        root.applyCss();
        root.layout();

        // 0 -> Sweep 0° (unten links bei 225° in JavaFX-Arc-Koordinaten)
        encoder.setValue(0);
        encoder.layout();
        assertThat(encoder.getValueArc().getLength()).isCloseTo(0.0, within(0.1));

        // 255 -> voller -270° Sweep im Uhrzeigersinn (bis unten rechts)
        encoder.setValue(255);
        encoder.layout();
        assertThat(encoder.getValueArc().getLength()).isCloseTo(-270.0, within(0.1));

        // 128 -> ca. -135° Sweep (oben Mitte)
        encoder.setValue(128);
        encoder.layout();
        assertThat(encoder.getValueArc().getLength()).isCloseTo(-135.5, within(1.5));
    }

    @Test
    @DisplayName("Sollte Drehen nur per Linksklick-Drag auf dem inneren Drehknopf erlauben und Klicks außerhalb ignorieren")
    void shouldOnlyDragViaInnerKnobUpAndDown() {
        HardwareEncoder encoder = new HardwareEncoder();
        encoder.setPrefSize(96, 96);
        encoder.setValue(100);

        StackPane root = new StackPane(encoder);
        new Scene(root, 140, 140);
        root.applyCss();
        root.layout();

        // Klick/Drag außerhalb des Drehknopfs (Ecke der Pane) darf nichts ändern
        encoder.fireEvent(new MouseEvent(MouseEvent.MOUSE_PRESSED, 2, 2, 2, 200,
                MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, true, false, false, null));
        encoder.fireEvent(new MouseEvent(MouseEvent.MOUSE_DRAGGED, 2, -50, 2, 120,
                MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, true, false, false, null));
        encoder.fireEvent(new MouseEvent(MouseEvent.MOUSE_RELEASED, 2, -50, 2, 120,
                MouseButton.PRIMARY, 1, false, false, false, false, false, false, false, true, false, false, null));
        assertThat(encoder.getValue()).isEqualTo(100);

        // Linksklick-Drag auf den inneren Drehknopf nach oben erhöht den Wert, nach unten verringert ihn
        double cx = encoder.getInnerKnob().getCenterX();
        double cy = encoder.getInnerKnob().getCenterY();
        encoder.getInnerKnob().fireEvent(new MouseEvent(MouseEvent.MOUSE_PRESSED, cx, cy, cx, 200,
                MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, true, false, false, null));
        encoder.getInnerKnob().fireEvent(new MouseEvent(MouseEvent.MOUSE_DRAGGED, cx, cy - 40, cx, 160,
                MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, true, false, false, null));
        assertThat(encoder.getValue()).isGreaterThan(100);

        encoder.getInnerKnob().fireEvent(new MouseEvent(MouseEvent.MOUSE_DRAGGED, cx, cy + 40, cx, 240,
                MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, true, false, false, null));
        assertThat(encoder.getValue()).isLessThan(100);

        encoder.getInnerKnob().fireEvent(new MouseEvent(MouseEvent.MOUSE_RELEASED, cx, cy + 40, cx, 240,
                MouseButton.PRIMARY, 1, false, false, false, false, false, false, false, true, false, false, null));
    }
}
