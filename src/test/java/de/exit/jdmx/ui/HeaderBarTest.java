package de.exit.jdmx.ui;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-Tests für {@link HeaderBar}.
 */
class HeaderBarTest {

    @BeforeAll
    static void initJavaFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Bereits initialisiert
        }
    }

    @Test
    @DisplayName("Sollte Brand-Button mit Logo-Graphic links und Text jdmx ohne Border erzeugen")
    void shouldCreateBrandButtonInHeader() {
        HeaderBar headerBar = new HeaderBar();
        assertThat(headerBar.getChildren()).isNotEmpty();

        Node firstNode = headerBar.getChildren().getFirst();
        assertThat(firstNode).isInstanceOf(Button.class);

        Button brandBtn = (Button) firstNode;
        assertThat(brandBtn.getText()).isEqualTo("jdmx");
        assertThat(brandBtn.getGraphic()).isNotNull();
        assertThat(brandBtn.getStyleClass()).contains("brand-button");
    }

    @Test
    @DisplayName("Sollte Tab 2 als LightDesk und Tab 5 als I/O Patch benennen")
    void shouldNameSecondTabLightDeskAndFifthTabIoPatch() {
        HeaderBar headerBar = new HeaderBar();
        assertThat(headerBar.getTabButtons()).hasSize(5);
        assertThat(headerBar.getTabButtons().get(1).getText()).isEqualTo("LightDesk");
        assertThat(headerBar.getTabButtons().get(4).getText()).isEqualTo("I/O Patch");
    }

    @Test
    @DisplayName("Sollte grünen Tap-Tempo-Button mit Standard-BPM 120 und Tooltip erzeugen")
    void shouldCreateTapTempoButtonWithDefaultBpmAndGreenStyle() {
        HeaderBar headerBar = new HeaderBar();
        Button tapBtn = headerBar.getTapTempoButton();

        assertThat(tapBtn).isNotNull();
        assertThat(tapBtn.getStyleClass()).contains("btn-tap-tempo");
        assertThat(headerBar.getBpm()).isEqualTo(120);
        assertThat(tapBtn.getText()).isEqualTo("120");
        assertThat(tapBtn.getTooltip()).isNotNull();
    }

    @Test
    @DisplayName("Sollte BPM-Wert auf Grenzwerte 30..300 begrenzen und Button-Text aktualisieren")
    void shouldClampAndUpdateBpmTextOnSetBpm() {
        HeaderBar headerBar = new HeaderBar();

        headerBar.setBpm(140);
        assertThat(headerBar.getBpm()).isEqualTo(140);
        assertThat(headerBar.getTapTempoButton().getText()).isEqualTo("140");

        headerBar.setBpm(10);
        assertThat(headerBar.getBpm()).isEqualTo(30);
        assertThat(headerBar.getTapTempoButton().getText()).isEqualTo("30");

        headerBar.setBpm(500);
        assertThat(headerBar.getBpm()).isEqualTo(300);
        assertThat(headerBar.getTapTempoButton().getText()).isEqualTo("300");
    }

    @Test
    @DisplayName("Sollte BPM beim Tippen im Takt berechnen und Pausen über 2000ms zurücksetzen")
    void shouldUpdateBpmOnTapWithTimestamps() {
        HeaderBar headerBar = new HeaderBar();

        headerBar.recordTapAt(1_000L);
        assertThat(headerBar.getBpm()).isEqualTo(120);

        headerBar.recordTapAt(1_400L);
        assertThat(headerBar.getBpm()).isEqualTo(150);
        assertThat(headerBar.getTapTempoButton().getText()).isEqualTo("150");

        headerBar.recordTapAt(1_800L);
        assertThat(headerBar.getBpm()).isEqualTo(150);

        // Lange Pause (> 2000 ms) startet neue Tap-Serie ohne Sprung
        headerBar.recordTapAt(5_000L);
        assertThat(headerBar.getBpm()).isEqualTo(150);

        // Neuer Takt mit 600 ms Abstand = 100 BPM
        headerBar.recordTapAt(5_600L);
        assertThat(headerBar.getBpm()).isEqualTo(100);
        assertThat(headerBar.getTapTempoButton().getText()).isEqualTo("100");
    }

    @Test
    @DisplayName("Sollte registrierten Tap-Tempo-Handler beim Button-Klick auslösen")
    void shouldInvokeTapTempoHandlerOnButtonFire() {
        HeaderBar headerBar = new HeaderBar();
        int[] calls = {0};
        headerBar.setOnTapTempo(() -> calls[0]++);

        headerBar.getTapTempoButton().fire();

        assertThat(calls[0]).isEqualTo(1);
    }

    @Test
    @DisplayName("Sollte bei triggerBeatPulse die CSS-Klasse tap-flash aktivieren, wenn Live aktiv ist")
    void shouldApplyTapFlashClassOnBeatPulse() {
        HeaderBar headerBar = new HeaderBar();
        assertThat(headerBar.isLiveBeatPulseEnabled()).isFalse();

        headerBar.setLiveBeatPulseEnabled(true);
        headerBar.triggerBeatPulse();

        assertThat(headerBar.getTapTempoButton().getStyleClass()).contains("tap-flash");
    }

    @Test
    @DisplayName("Sollte Live-Beat-Blinken standardmäßig aus haben, umschaltbar sein und TempoNumpadPopup bereitstellen")
    void shouldToggleLiveBeatPulseAndProvideNumpadPopup() {
        HeaderBar headerBar = new HeaderBar();
        assertThat(headerBar.getTempoNumpadPopup()).isNotNull();
        assertThat(headerBar.isLiveBeatPulseEnabled()).isFalse();

        headerBar.triggerBeatPulse();
        assertThat(headerBar.getTapTempoButton().getStyleClass()).doesNotContain("tap-flash");

        headerBar.setLiveBeatPulseEnabled(true);
        headerBar.triggerBeatPulse();
        assertThat(headerBar.getTapTempoButton().getStyleClass()).contains("tap-flash");

        headerBar.setLiveBeatPulseEnabled(false);
        assertThat(headerBar.getTapTempoButton().getStyleClass()).doesNotContain("tap-flash");
    }
}
