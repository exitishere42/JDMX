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
        card.getStyleClass().add("modal-card");
        card.setMaxWidth(720);
        card.setMaxHeight(580);
        card.setPadding(new Insets(20));
        card.setStyle("-fx-background-color: #1E1E1E; -fx-background-radius: 4; -fx-border-color: #27272A; -fx-border-radius: 4; -fx-border-width: 1;");

        // Header
        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        de.exit.jdmx.ui.icon.LucideIcon titleIcon = new de.exit.jdmx.ui.icon.LucideIcon(
                "audio-waveform", 16, javafx.scene.paint.Color.web("#38BDF8"));
        Label title = new Label("Sound2Light");
        title.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: #F4F4F5;");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button closeBtn = new Button();
        closeBtn.setGraphic(new de.exit.jdmx.ui.icon.LucideIcon("x", 16, javafx.scene.paint.Color.web("#A1A1AA")));
        closeBtn.setStyle("-fx-background-color: transparent; -fx-padding: 4; -fx-cursor: hand;");
        closeBtn.setOnAction(e -> close(onClose));
        header.getChildren().addAll(titleIcon, title, spacer, closeBtn);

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

        // Device Groups Tabelle / Liste
        Label groupsHeader = new Label("Device Groups");
        groupsHeader.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #F4F4F5;");
        de.exit.jdmx.ui.icon.LucideIcon helpIcon = new de.exit.jdmx.ui.icon.LucideIcon(
                "help-circle", 14, javafx.scene.paint.Color.web("#A1A1AA"));
        javafx.scene.control.Tooltip helpTip = new javafx.scene.control.Tooltip(
                "Farb-Rolle: PRIMARY (Hauptfarbe), ACCENT (Gegenfarbe), MIXED (abwechselnd)\n"
                        + "Dimmer-Modus: BASE (ruhiges Basislicht), BEAT_PULSE (alle pulsen im Takt), SPLIT (Hälfte ruhig, Hälfte pulst im Takt), OFF (dunkel)\n"
                        + "Pan / Tilt invertieren: Spiegelt die Bewegung (z. B. für links/rechts an der U-Traverse)\n"
                        + "Phasenversatz: Zeitlicher Versatz (0°, 90°, 180°) für Wellen/Symmetrie\n"
                        + "Strobe erlaubt: Erlaubt der Gruppe Strobe-Bursts bei Peaks"
        );
        helpTip.setShowDelay(javafx.util.Duration.millis(150));
        javafx.scene.control.Tooltip.install(helpIcon, helpTip);
        HBox groupsHeaderRow = new HBox(6, groupsHeader, helpIcon);
        groupsHeaderRow.setAlignment(Pos.CENTER_LEFT);
        VBox groupsListBox = new VBox(6);
        var groups = sound2LightService.getDeviceGroups();
        if (groups.isEmpty()) {
            Label emptyLbl = new Label("Keine Device Groups vorhanden");
            emptyLbl.setStyle("-fx-font-size: 11px; -fx-text-fill: #71717A;");
            groupsListBox.getChildren().add(emptyLbl);
        } else {
            for (var group : groups) {
                groupsListBox.getChildren().add(createGroupProfileRow(group));
            }
        }
        javafx.scene.control.ScrollPane groupsScroll = new javafx.scene.control.ScrollPane(groupsListBox);
        groupsScroll.setFitToWidth(true);
        groupsScroll.setPrefHeight(160);
        groupsScroll.setStyle("-fx-background: #18181B; -fx-background-color: #18181B; -fx-border-color: #2E2E2E; -fx-border-radius: 4;");

        card.getChildren().addAll(header, audioLabel, audioBox, moodRow, metersBox, locksBox, groupsHeaderRow, groupsScroll);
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

    private HBox createGroupProfileRow(de.exit.jdmx.core.model.ExplorerItem group) {
        de.exit.sound2light.api.GroupProfile p = group.getSound2LightProfile();

        Label nameLbl = new Label(group.getName());
        nameLbl.setMinWidth(95);
        nameLbl.setMaxWidth(95);
        nameLbl.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #E4E4E7;");

        ComboBox<de.exit.sound2light.api.GroupProfile.ColorRole> colorBox = new ComboBox<>();
        colorBox.getItems().setAll(de.exit.sound2light.api.GroupProfile.ColorRole.values());
        colorBox.setValue(p.colorRole());

        ComboBox<de.exit.sound2light.api.GroupProfile.DimmerMode> dimmerBox = new ComboBox<>();
        dimmerBox.getItems().setAll(de.exit.sound2light.api.GroupProfile.DimmerMode.values());
        dimmerBox.setValue(p.dimmerMode());

        ComboBox<Double> phaseBox = new ComboBox<>();
        phaseBox.getItems().setAll(0.0, 90.0, 180.0);
        phaseBox.setValue(p.phaseOffsetDeg());

        CheckBox invPan = new CheckBox("Pan inv");
        invPan.setSelected(p.invertPan());
        invPan.setStyle("-fx-text-fill: #E4E4E7; -fx-font-size: 11px;");

        CheckBox invTilt = new CheckBox("Tilt inv");
        invTilt.setSelected(p.invertTilt());
        invTilt.setStyle("-fx-text-fill: #E4E4E7; -fx-font-size: 11px;");

        CheckBox allowStrobe = new CheckBox("Strobe");
        allowStrobe.setSelected(p.allowStrobe());
        allowStrobe.setStyle("-fx-text-fill: #E4E4E7; -fx-font-size: 11px;");

        Runnable saveProfile = () -> group.setSound2LightProfile(new de.exit.sound2light.api.GroupProfile(
                colorBox.getValue(),
                dimmerBox.getValue(),
                invPan.isSelected(),
                invTilt.isSelected(),
                phaseBox.getValue() != null ? phaseBox.getValue() : 0.0,
                allowStrobe.isSelected()
        ));

        colorBox.setOnAction(e -> saveProfile.run());
        dimmerBox.setOnAction(e -> saveProfile.run());
        phaseBox.setOnAction(e -> saveProfile.run());
        invPan.setOnAction(e -> saveProfile.run());
        invTilt.setOnAction(e -> saveProfile.run());
        allowStrobe.setOnAction(e -> saveProfile.run());

        HBox row = new HBox(6, nameLbl, colorBox, dimmerBox, phaseBox, invPan, invTilt, allowStrobe);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(4, 6, 4, 6));
        return row;
    }
}
