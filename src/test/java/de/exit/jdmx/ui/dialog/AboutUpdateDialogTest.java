package de.exit.jdmx.ui.dialog;

import de.exit.jdmx.core.model.UpdateChannel;
import de.exit.jdmx.service.UpdateService;
import de.exit.jdmx.ui.MainWindow;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-Tests für den Update-Dialog {@link AboutUpdateDialog}.
 * Prüft den Aufbau des UI-Kartenlayouts, die Anzeige der installierten Version
 * und die Reaktionsfähigkeit der Steuerelemente.
 */
class AboutUpdateDialogTest {

    @BeforeAll
    static void initJavaFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // JavaFX Toolkit aktiv
        }
    }

    @Test
    @DisplayName("Sollte Dialog-Karte mit aktuellem Versionsstand initialisieren")
    void shouldInitializeUpdateDialogCard() {
        AboutUpdateDialog dialog = new AboutUpdateDialog(null);
        VBox view = (VBox) dialog.getView();

        assertThat(view).isNotNull();
        assertThat(view.getStyleClass()).contains("settings-dialog-card");
        assertThat(dialog.getLblCurrentVersion().getText()).contains(UpdateService.CURRENT_VERSION);
        assertThat(dialog.getLblCurrentTimestamp()).isNotNull();
        assertThat(dialog.getLblLatestTimestamp()).isNotNull();
        assertThat(dialog.getBtnClose()).isNotNull();
        assertThat(dialog.getMarkdownChangelog()).isNotNull();
    }

    @Test
    @DisplayName("Sollte Kanal-Umschalter (Release / Snapshot) initialisieren und umschalten")
    void shouldToggleUpdateChannel() {
        MainWindow mainWindow = new MainWindow();
        AboutUpdateDialog dialog = new AboutUpdateDialog(mainWindow);

        assertThat(dialog.getBtnChannelRelease()).isNotNull();
        assertThat(dialog.getBtnChannelSnapshot()).isNotNull();

        // Klick auf Release
        dialog.getBtnChannelRelease().fire();
        assertThat(dialog.getCurrentChannel()).isEqualTo(UpdateChannel.RELEASE);
        assertThat(mainWindow.getSettingsService().getUpdateChannel()).isEqualTo(UpdateChannel.RELEASE);

        // Klick auf Snapshot
        dialog.getBtnChannelSnapshot().fire();
        assertThat(dialog.getCurrentChannel()).isEqualTo(UpdateChannel.SNAPSHOT);
        assertThat(mainWindow.getSettingsService().getUpdateChannel()).isEqualTo(UpdateChannel.SNAPSHOT);
    }

    @Test
    @DisplayName("Sollte Overlay bei Klick auf Schließen-Button ausblenden")
    void shouldHideOverlayOnClose() {
        MainWindow mainWindow = new MainWindow();
        AboutUpdateDialog dialog = new AboutUpdateDialog(mainWindow);

        mainWindow.showOverlay(dialog.getView());
        assertThat(mainWindow.isOverlayShowing()).isTrue();

        dialog.getBtnClose().fire();
        assertThat(mainWindow.isOverlayShowing()).isFalse();
    }
}
