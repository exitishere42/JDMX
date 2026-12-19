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
 * Unit-Tests für {@link HardwareFader} (0–255 Wertbindung, Slot-Zentrierung, Grip-Rillen und Maus-Mapping).
 */
class HardwareFaderTest {

    @BeforeAll
    static void initJavaFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Toolkit bereits aktiv
        }
    }

    @Test
    @DisplayName("Sollte Werte auf 0..255 begrenzen und Callbacks/Bindings sauber aktualisieren")
    void shouldClampValuesBetweenZeroAnd255AndNotify() {
        HardwareFader fader = new HardwareFader();
        AtomicInteger latest = new AtomicInteger(-1);
        fader.setOnValueChanged(latest::set);

        assertThat(fader.getValue()).isEqualTo(0);

        fader.setValue(128);
        assertThat(fader.getValue()).isEqualTo(128);
        assertThat(latest.get()).isEqualTo(128);

        fader.setValue(255);
        assertThat(fader.getValue()).isEqualTo(255);
        assertThat(latest.get()).isEqualTo(255);

        fader.setValue(999);
        assertThat(fader.getValue()).isEqualTo(255);

        fader.setValue(-20);
        assertThat(fader.getValue()).isEqualTo(0);
    }

    @Test
    @DisplayName("Sollte Fader-Kappe sauber im Slot zentrieren und bei 0, 128, 255 exakt positionieren")
    void shouldCenterCapInSlotAndPositionAt0_128_255() {
        HardwareFader fader = new HardwareFader();
        fader.setPrefSize(56, 220);

        StackPane root = new StackPane(fader);
        Scene scene = new Scene(root, 120, 260);
        root.applyCss();
        root.layout();

        // Kappe muss Grip-Rillen und zentrale Ableselinie enthalten
        assertThat(fader.getGripGrooveCount()).isGreaterThanOrEqualTo(4);
        assertThat(fader.getCenterIndicatorLine()).isNotNull();

        double slotCenterX = fader.getTrackSlot().getLayoutX() + fader.getTrackSlot().getWidth() / 2.0;
        double capCenterX = fader.getFaderCap().getLayoutX() + fader.getFaderCap().getWidth() / 2.0;
        assertThat(capCenterX).isCloseTo(slotCenterX, within(0.5));

        // Position bei 0 (unten), 128 (Mitte), 255 (oben)
        fader.setValue(0);
        fader.layout();
        double yAt0 = fader.getFaderCap().getLayoutY();

        fader.setValue(128);
        fader.layout();
        double yAt128 = fader.getFaderCap().getLayoutY();

        fader.setValue(255);
        fader.layout();
        double yAt255 = fader.getFaderCap().getLayoutY();

        assertThat(yAt255).isLessThan(yAt128);
        assertThat(yAt128).isLessThan(yAt0);
        assertThat(yAt128).isCloseTo((yAt0 + yAt255) / 2.0, within(1.0));
    }

    @Test
    @DisplayName("Sollte vertikale Mausposition präzise auf 0..255 mappen")
    void shouldMapVerticalPointerYTo0To255() {
        HardwareFader fader = new HardwareFader();
        fader.setPrefSize(56, 220);

        StackPane root = new StackPane(fader);
        new Scene(root, 120, 260);
        root.applyCss();
        root.layout();

        double topCenterY = HardwareFader.CAP_HEIGHT / 2.0;
        double bottomCenterY = fader.getHeight() - HardwareFader.CAP_HEIGHT / 2.0;
        double midCenterY = (topCenterY + bottomCenterY) / 2.0;

        assertThat(fader.valueFromLocalY(topCenterY)).isEqualTo(255);
        assertThat(fader.valueFromLocalY(bottomCenterY)).isEqualTo(0);
        assertThat(fader.valueFromLocalY(midCenterY)).isBetween(127, 128);
        assertThat(fader.valueFromLocalY(-50.0)).isEqualTo(255);
        assertThat(fader.valueFromLocalY(999.0)).isEqualTo(0);
    }

    @Test
    @DisplayName("Sollte zwischen HARDWARE- und DASLIGHT-Stil sauber umschalten")
    void shouldSwitchBetweenHardwareAndDaslightStyle() {
        HardwareFader fader = new HardwareFader();
        assertThat(fader.getFaderStyle()).isEqualTo(HardwareFader.FaderStyle.HARDWARE);
        assertThat(fader.getStyleClass()).doesNotContain("hardware-fader-daslight");

        fader.setFaderStyle(HardwareFader.FaderStyle.DASLIGHT);
        assertThat(fader.getFaderStyle()).isEqualTo(HardwareFader.FaderStyle.DASLIGHT);
        assertThat(fader.getStyleClass()).contains("hardware-fader-daslight");

        fader.setPrefSize(56, 220);
        StackPane root = new StackPane(fader);
        new Scene(root, 120, 260);
        root.applyCss();
        root.layout();
        assertThat(fader.getFaderCap().getWidth()).isEqualTo(27.0);
        assertThat(fader.getFaderCap().getHeight()).isEqualTo(34.0);
    }

    @Test
    @DisplayName("Sollte Verschieben nur über den Control Knob (faderCap) erlauben und Klicks außerhalb ignorieren")
    void shouldOnlyDragViaControlKnobAndIgnoreOuterClicks() {
        HardwareFader fader = new HardwareFader();
        fader.setPrefSize(56, 220);
        fader.setValue(0);

        StackPane root = new StackPane(fader);
        new Scene(root, 120, 260);
        root.applyCss();
        root.layout();

        // Klick und Drag direkt auf den äußeren Fader-Bereich (außerhalb des Knobs) dürfen nichts ändern
        fader.fireEvent(new MouseEvent(MouseEvent.MOUSE_PRESSED, 28, 30, 28, 30,
                MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, true, false, false, null));
        fader.fireEvent(new MouseEvent(MouseEvent.MOUSE_DRAGGED, 28, 20, 28, 20,
                MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, true, false, false, null));
        fader.fireEvent(new MouseEvent(MouseEvent.MOUSE_RELEASED, 28, 20, 28, 20,
                MouseButton.PRIMARY, 1, false, false, false, false, false, false, false, true, false, false, null));
        assertThat(fader.getValue()).isEqualTo(0);

        // Klick und Drag auf den Control Knob (faderCap) müssen den Wert sauber verstellen
        double capCenterX = fader.getFaderCap().getWidth() / 2.0;
        double capCenterY = fader.getFaderCap().getHeight() / 2.0;
        fader.getFaderCap().fireEvent(new MouseEvent(MouseEvent.MOUSE_PRESSED, capCenterX, capCenterY, capCenterX, capCenterY,
                MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, true, false, false, null));
        assertThat(fader.getFaderCap().getStyleClass()).contains("dragging");
        fader.getFaderCap().fireEvent(new MouseEvent(MouseEvent.MOUSE_DRAGGED, capCenterX, capCenterY - 80.0, capCenterX, capCenterY - 80.0,
                MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, true, false, false, null));
        assertThat(fader.getFaderCap().getStyleClass()).contains("dragging");
        fader.getFaderCap().fireEvent(new MouseEvent(MouseEvent.MOUSE_RELEASED, capCenterX, capCenterY - 80.0, capCenterX, capCenterY - 80.0,
                MouseButton.PRIMARY, 1, false, false, false, false, false, false, false, true, false, false, null));
        assertThat(fader.getFaderCap().getStyleClass()).doesNotContain("dragging");
        assertThat(fader.getValue()).isGreaterThan(0);
    }
}
