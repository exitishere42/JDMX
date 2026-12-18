package de.exit.jdmx.ui.menu;

import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ToggleButton;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-Tests für {@link TempoNumpadPopup}.
 */
class TempoNumpadPopupTest {

    @BeforeAll
    static void initJavaFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Bereits initialisiert
        }
    }

    @Test
    @DisplayName("Sollte BPM per Numpad eingeben, auf 30..300 begrenzen und bestätigen")
    void shouldEnterAndConfirmBpmViaNumpad() {
        TempoNumpadPopup popup = new TempoNumpadPopup();
        AtomicInteger confirmed = new AtomicInteger(-1);
        popup.setOnBpmConfirmed(confirmed::set);

        popup.prepareForShow(120, true);
        assertThat(popup.getDisplayText()).isEqualTo("120 BPM");

        popup.pressDigit(1);
        popup.pressDigit(3);
        popup.pressDigit(5);
        assertThat(popup.getDisplayText()).isEqualTo("135 BPM");

        popup.confirmInput();
        assertThat(confirmed.get()).isEqualTo(135);

        // Untergrenze 30
        popup.prepareForShow(135, true);
        popup.pressDigit(1);
        popup.pressDigit(0);
        popup.confirmInput();
        assertThat(confirmed.get()).isEqualTo(30);

        // Obergrenze 300
        popup.prepareForShow(30, true);
        popup.pressDigit(9);
        popup.pressDigit(9);
        popup.pressDigit(9);
        popup.confirmInput();
        assertThat(confirmed.get()).isEqualTo(300);
    }

    @Test
    @DisplayName("Sollte Eingabe per Clear zurücksetzen und 3 untere Buttons (T1, T2, Live) bereitstellen")
    void shouldClearInputAndProvideThreeBottomButtons() {
        TempoNumpadPopup popup = new TempoNumpadPopup();
        popup.prepareForShow(120, false);

        popup.pressDigit(1);
        popup.pressDigit(4);
        assertThat(popup.getDisplayText()).isEqualTo("14 BPM");

        popup.clearInput();
        assertThat(popup.getDisplayText()).isEqualTo("120 BPM");

        Button t1 = popup.getTempButton1();
        Button t2 = popup.getTempButton2();
        ToggleButton liveBtn = popup.getLiveToggleButton();

        assertThat(t1.getText()).isEqualTo("T1");
        assertThat(t2.getText()).isEqualTo("T2");
        assertThat(liveBtn.getText()).isEqualTo("Live");
        assertThat(liveBtn.isSelected()).isFalse();

        AtomicBoolean liveState = new AtomicBoolean(false);
        popup.setOnLiveToggled(liveState::set);
        liveBtn.fire();
        assertThat(liveState.get()).isTrue();
    }
}
