package de.exit.jdmx.ui.matrix;

import de.exit.jdmx.service.Sound2LightService;
import de.exit.sound2light.api.MusicFrame;
import de.exit.sound2light.director.ShowDirector;
import javafx.animation.AnimationTimer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * In-App-Overlay zur Konfiguration der {@link Sound2LightService}-Engine
 * (Audioquelle, Live-Frequenzbalken Sub/Kick/Mid/High, Mood-Anzeige und Locks).
 */
public class Sound2LightSettingsOverlay extends StackPane {

    private final Sound2LightService sound2LightService;
    private final AnimationTimer meterTimer;

    /**
     * Erstellt das Sound2Light-Konfigurations-Overlay.
     *
     * @param sound2LightService der anzubindende Sound2Light-Service
     * @param onClose            Callback zum Schließen des Overlays
     */
    public Sound2LightSettingsOverlay(Sound2LightService sound2LightService, Runnable onClose) {
        this.sound2LightService = sound2LightService;

        setStyle("-fx-background-color: rgba(0, 0, 0, 0.65);");
        setAlignment(Pos.CENTER);

        VBox card = new VBox(14);
        card.setMaxWidth(380);
        card.setMaxHeight(420);
        card.setPadding(new Insets(18));
        card.setStyle("-fx-background-color: #1E1E1E; -fx-background-radius: 6; -fx-border-color: #2E2E2E; -fx-border-radius: 6; -fx-border-width: 1;");

        // Header
        HBox header = new HBox(8);
        header.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("Sound2Light");
        title.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: #F4F4F5;");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button closeBtn = new Button("✕");
        closeBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: #A1A1AA; -fx-font-size: 13px; -fx-cursor: hand;");
        closeBtn.setOnAction(e -> close(onClose));
        header.getChildren().addAll(title, spacer, closeBtn);

        // Audioquelle
        Label audioLabel = new Label("Audioquelle");
        audioLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #A1A1AA;");
        ComboBox<String> audioBox = new ComboBox<>();
        audioBox.setMaxWidth(Double.MAX_VALUE);
        audioBox.getItems().setAll(sound2LightService.listAudioSources());
        audioBox.setValue(sound2LightService.getSelectedAudioSource());
        audioBox.setOnAction(e -> sound2LightService.setSelectedAudioSource(audioBox.getValue()));

        // Mood
        HBox moodRow = new HBox(8);
        moodRow.setAlignment(Pos.CENTER_LEFT);
        Label moodTitle = new Label("Mood:");
        moodTitle.setStyle("-fx-font-size: 12px; -fx-text-fill: #A1A1AA;");
        Label moodValue = new Label("QUIET");
        moodValue.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #38BDF8;");
        moodRow.getChildren().addAll(moodTitle, moodValue);

        // Live-Balken: Sub, Kick, Mid, High
        ProgressBar subBar = createMeterBar();
        ProgressBar kickBar = createMeterBar();
        ProgressBar midBar = createMeterBar();
        ProgressBar highBar = createMeterBar();
        VBox metersBox = new VBox(6,
                createMeterRow("Sub", subBar),
                createMeterRow("Kick", kickBar),
                createMeterRow("Mid", midBar),
                createMeterRow("High", highBar)
        );

        // 3 Locks
        CheckBox lockColor = new CheckBox("Farbe sperren");
        lockColor.setSelected(sound2LightService.getLocks().isColorLocked());
        lockColor.setStyle("-fx-text-fill: #E4E4E7;");
        lockColor.setOnAction(e -> sound2LightService.getLocks().setColorLocked(lockColor.isSelected()));

        CheckBox lockMovement = new CheckBox("Bewegung sperren");
        lockMovement.setSelected(sound2LightService.getLocks().isMovementLocked());
        lockMovement.setStyle("-fx-text-fill: #E4E4E7;");
        lockMovement.setOnAction(e -> sound2LightService.getLocks().setMovementLocked(lockMovement.isSelected()));

        CheckBox disableStrobe = new CheckBox("Strobe aus");
        disableStrobe.setSelected(sound2LightService.getLocks().isStrobeDisabled());
        disableStrobe.setStyle("-fx-text-fill: #E4E4E7;");
        disableStrobe.setOnAction(e -> sound2LightService.getLocks().setStrobeDisabled(disableStrobe.isSelected()));

        VBox locksBox = new VBox(6, lockColor, lockMovement, disableStrobe);

        card.getChildren().addAll(header, audioLabel, audioBox, moodRow, metersBox, locksBox);
        getChildren().add(card);

        setOnMouseClicked(e -> {
            if (e.getTarget() == this) {
                close(onClose);
            }
        });

        this.meterTimer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                MusicFrame frame = sound2LightService.getCurrentMusicFrame();
                if (frame != null && sound2LightService.isEnabled()) {
                    subBar.setProgress(clamp01(frame.subBassEnergy()));
                    kickBar.setProgress(clamp01(frame.kickEnergy()));
                    midBar.setProgress(clamp01(frame.midEnergy()));
                    highBar.setProgress(clamp01(frame.highEnergy()));
                    ShowDirector.EnergyMood mood = sound2LightService.getCurrentMood();
                    moodValue.setText(mood != null ? mood.name() : "QUIET");
                } else {
                    subBar.setProgress(0);
                    kickBar.setProgress(0);
                    midBar.setProgress(0);
                    highBar.setProgress(0);
                    moodValue.setText("QUIET");
                }
            }
        };
        meterTimer.start();
    }

    private void close(Runnable onClose) {
        meterTimer.stop();
        if (onClose != null) {
            onClose.run();
        }
    }

    private ProgressBar createMeterBar() {
        ProgressBar bar = new ProgressBar(0);
        bar.setMaxWidth(Double.MAX_VALUE);
        bar.setPrefHeight(10);
        HBox.setHgrow(bar, Priority.ALWAYS);
        return bar;
    }

    private HBox createMeterRow(String labelText, ProgressBar bar) {
        Label lbl = new Label(labelText);
        lbl.setMinWidth(42);
        lbl.setStyle("-fx-font-size: 11px; -fx-text-fill: #A1A1AA;");
        HBox row = new HBox(8, lbl, bar);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }
}
