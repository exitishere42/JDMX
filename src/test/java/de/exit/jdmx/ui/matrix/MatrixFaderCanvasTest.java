package de.exit.jdmx.ui.matrix;

import de.exit.jdmx.core.model.FaderDesign;
import javafx.application.Platform;
import javafx.scene.input.MouseButton;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-Tests für {@link MatrixFaderCanvas} (LightDesk-Hardware-Fader-Look in der Button Matrix).
 */
class MatrixFaderCanvasTest {

    @BeforeAll
    static void initJavaFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
        }
    }

    @Test
    @DisplayName("MatrixFaderCanvas klemmt Werte sauber auf 0..255 und unterstützt FaderDesign")
    void testValueClampingAndDesign() {
        MatrixFaderCanvas fader = new MatrixFaderCanvas(80, 170);

        fader.setValue(-10);
        assertThat(fader.getValue()).isEqualTo(0);

        fader.setValue(300);
        assertThat(fader.getValue()).isEqualTo(255);

        fader.setValue(128);
        assertThat(fader.getValue()).isEqualTo(128);

        assertThat(fader.getFaderDesign()).isEqualTo(FaderDesign.HARDWARE);
        fader.setFaderDesign(FaderDesign.MODERN);
        assertThat(fader.getFaderDesign()).isEqualTo(FaderDesign.MODERN);
    }

    @Test
    @DisplayName("Klick außerhalb des Knobs verändert den Fader-Wert nicht")
    void testClickOutsideKnobDoesNotJumpValue() {
        MatrixFaderCanvas fader = new MatrixFaderCanvas(80, 170);
        fader.setValue(0); // Knob steht ganz unten

        // Klick ganz oben (außerhalb des Knobs)
        fader.handleMousePressed(40.0, 20.0, MouseButton.PRIMARY);
        fader.handleMouseDragged(40.0, 25.0);
        fader.handleMouseReleased();

        assertThat(fader.getValue()).isEqualTo(0);
    }

    @Test
    @DisplayName("Drag direkt auf dem Knob verändert den Fader-Wert stufenlos")
    void testDragOnKnobChangesValue() {
        MatrixFaderCanvas fader = new MatrixFaderCanvas(80, 170);
        fader.setValue(0);

        double knobY = fader.getKnobCenterY(0);
        fader.handleMousePressed(40.0, knobY, MouseButton.PRIMARY);
        fader.handleMouseDragged(40.0, knobY - 60.0);
        fader.handleMouseReleased();

        assertThat(fader.getValue()).isGreaterThan(0);
    }
}
