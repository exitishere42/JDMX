package de.exit.jdmx.ui.matrix;

import de.exit.jdmx.core.model.ExplorerItem;
import de.exit.jdmx.service.Sound2LightService;
import de.exit.jdmx.ui.icon.LucideIcon;
import de.exit.jdmx.ui.theme.StudioTheme;
import de.exit.sound2light.api.GroupProfile;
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
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.util.Duration;

import java.util.List;

/**
 * Modales In-App-Overlay zur Konfiguration der {@link Sound2LightService}-Engine.
 * Folgt exakt dem JDMX-Dialogstandard ({@code settings-dialog-card}, wie {@code RenameItemDialog}).
 */
public class Sound2LightSettingsOverlay extends VBox {

    private final Sound2LightService sound2LightService;
    private final AnimationTimer meterTimer;

    /**
     * Erstellt die modale Sound2Light-Einstellungskarte (direkt für {@code MainWindow.showOverlay(...)}).
     *
     * @param sound2LightService der anzubindende Sound2Light-Service
     * @param onClose            Callback zum Schließen des Overlays
     */
    public Sound2LightSettingsOverlay(Sound2LightService sound2LightService, Runnable onClose) {
        super(14);
        this.sound2LightService = sound2LightService;

        getStyleClass().add("settings-dialog-card");
        setMinWidth(680);
        setPrefWidth(720);
        setMaxWidth(760);
        setMaxHeight(Region.USE_PREF_SIZE);

        // 1. Header (exakt wie RenameItemDialog)
        HBox header = buildHeader(onClose);

        // 2. Audioquelle
        VBox audioSection = new VBox(6);
        Label audioLabel = new Label("Audioquelle");
        audioLabel.setStyle("-fx-text-fill: #9CA3AF; -fx-font-size: 12px; -fx-font-weight: bold;");
        ComboBox<String> audioBox = new ComboBox<>();
        audioBox.setMaxWidth(Double.MAX_VALUE);
        audioBox.getItems().setAll(sound2LightService.listAudioSources());
        audioBox.setValue(sound2LightService.getSelectedAudioSource());
        audioBox.setOnAction(e -> sound2LightService.setSelectedAudioSource(audioBox.getValue()));
        audioSection.getChildren().addAll(audioLabel, audioBox);

        // 3. Divider
        Region div1 = createDivider();

        // 4. Live-Analyse (Mood + Sub/Kick/Mid/High)
        HBox moodRow = new HBox(8);
        moodRow.setAlignment(Pos.CENTER_LEFT);
        Label moodTitle = new Label("Stimmung");
        moodTitle.setStyle("-fx-text-fill: #9CA3AF; -fx-font-size: 12px; -fx-font-weight: bold;");
        Region moodSpacer = new Region();
        HBox.setHgrow(moodSpacer, Priority.ALWAYS);
        Label moodValue = new Label("QUIET");
        moodValue.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #38BDF8;");
        moodRow.getChildren().addAll(moodTitle, moodSpacer, moodValue);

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

        // 5. Locks in einer sauberen horizontalen Leiste
        CheckBox lockColor = createStyledCheckBox("Farbe sperren", sound2LightService.getLocks().isColorLocked());
        lockColor.setOnAction(e -> sound2LightService.getLocks().setColorLocked(lockColor.isSelected()));

        CheckBox lockMovement = createStyledCheckBox("Bewegung sperren", sound2LightService.getLocks().isMovementLocked());
        lockMovement.setOnAction(e -> sound2LightService.getLocks().setMovementLocked(lockMovement.isSelected()));

        CheckBox disableStrobe = createStyledCheckBox("Strobe aus", sound2LightService.getLocks().isStrobeDisabled());
        disableStrobe.setOnAction(e -> sound2LightService.getLocks().setStrobeDisabled(disableStrobe.isSelected()));

        HBox locksRow = new HBox(18, lockColor, lockMovement, disableStrobe);
        locksRow.setAlignment(Pos.CENTER_LEFT);

        // 6. Divider
        Region div2 = createDivider();

        // 7. Gerätegruppen (ohne schwarzes Viereck, mit echtem ?-Icon)
        VBox groupsSection = buildGroupsSection();

        // 8. Footer
        HBox footer = new HBox(10);
        footer.setAlignment(Pos.CENTER_RIGHT);
        footer.setPadding(new Insets(4, 0, 0, 0));

        Button btnResetOverrides = new Button("Overrides zurücksetzen");
        btnResetOverrides.getStyleClass().add("settings-btn-secondary");
        btnResetOverrides.setGraphic(new LucideIcon("rotate-ccw", 14, Color.web("#9CA3AF")));
        btnResetOverrides.setPrefHeight(32);
        btnResetOverrides.setOnAction(e -> sound2LightService.clearManualOverrides());

        Region footerSpacer = new Region();
        HBox.setHgrow(footerSpacer, Priority.ALWAYS);

        Button btnClose = new Button("Schließen");
        btnClose.getStyleClass().add("settings-btn-primary");
        btnClose.setGraphic(new LucideIcon("check", 14, StudioTheme.COLOR_ICON_GREEN));
        btnClose.setPrefHeight(32);
        btnClose.setOnAction(e -> close(onClose));
        footer.getChildren().addAll(btnResetOverrides, footerSpacer, btnClose);

        getChildren().addAll(header, audioSection, div1, moodRow, metersBox, locksRow, div2, groupsSection, footer);

        addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                close(onClose);
                event.consume();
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

    private HBox buildHeader(Runnable onClose) {
        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);

        LucideIcon icon = new LucideIcon("audio-lines", 18, Color.web("#38BDF8"));

        Label title = new Label("Sound2Light");
        title.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: #F9FAFB;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnClose = new Button();
        btnClose.getStyleClass().add("dialog-close-button");
        btnClose.setGraphic(new LucideIcon("x", 14, StudioTheme.COLOR_ICON_RED));
        btnClose.setOnAction(e -> close(onClose));

        header.getChildren().addAll(icon, title, spacer, btnClose);
        return header;
    }

    private VBox buildGroupsSection() {
        VBox section = new VBox(8);

        HBox headerRow = new HBox(6);
        headerRow.setAlignment(Pos.CENTER_LEFT);
        Label groupsHeader = new Label("Gerätegruppen");
        groupsHeader.setStyle("-fx-text-fill: #9CA3AF; -fx-font-size: 12px; -fx-font-weight: bold;");

        LucideIcon helpIcon = new LucideIcon("help-circle", 14, Color.web("#9CA3AF"));
        helpIcon.setStyle("-fx-cursor: hand;");
        Tooltip helpTip = new Tooltip(
                "Farb-Rolle: PRIMARY (Hauptfarbe), ACCENT (Gegenfarbe), MIXED (abwechselnd)\n"
                        + "Dimmer-Modus: BASE (ruhiges Basislicht), BEAT_PULSE (alle pulsen im Takt), SPLIT (Hälfte ruhig, Hälfte pulst im Takt), OFF (dunkel)\n"
                        + "Pan / Tilt invertieren: Spiegelt die Bewegung (z. B. für links/rechts an der U-Traverse)\n"
                        + "Phasenversatz: Zeitlicher Versatz (0°, 90°, 180°) für Wellen/Symmetrie\n"
                        + "Strobe erlaubt: Erlaubt der Gruppe Strobe-Bursts bei Peaks"
        );
        helpTip.setShowDelay(Duration.millis(120));
        Tooltip.install(helpIcon, helpTip);
        headerRow.getChildren().addAll(groupsHeader, helpIcon);

        List<ExplorerItem> groups = sound2LightService.getDeviceGroups();
        section.getChildren().add(headerRow);

        if (groups.isEmpty()) {
            Label emptyLbl = new Label("Keine Gerätegruppen vorhanden");
            emptyLbl.setStyle("-fx-font-size: 11px; -fx-text-fill: #71717A;");
            section.getChildren().add(emptyLbl);
        } else {
            VBox groupsListBox = new VBox(6);
            groupsListBox.setStyle("-fx-background-color: transparent;");
            for (ExplorerItem group : groups) {
                groupsListBox.getChildren().add(createGroupProfileRow(group));
            }
            ScrollPane groupsScroll = new ScrollPane(groupsListBox);
            groupsScroll.setFitToWidth(true);
            groupsScroll.setMaxHeight(180);
            groupsScroll.setStyle("-fx-background-color: transparent; -fx-background: transparent; -fx-border-color: transparent;");
            section.getChildren().add(groupsScroll);
        }

        return section;
    }

    private HBox createGroupProfileRow(ExplorerItem group) {
        GroupProfile p = group.getSound2LightProfile();

        CheckBox enabledBox = createStyledCheckBox("", group.isSound2LightEnabled());
        enabledBox.setTooltip(new Tooltip("Gruppe aktiv / komplett ausschalten"));

        Label nameLbl = new Label(group.getName());
        nameLbl.setMinWidth(95);
        nameLbl.setMaxWidth(95);
        nameLbl.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #E4E4E7;");

        ComboBox<GroupProfile.ColorRole> colorBox = new ComboBox<>();
        colorBox.getItems().setAll(GroupProfile.ColorRole.values());
        colorBox.setValue(p.colorRole());

        ComboBox<GroupProfile.DimmerMode> dimmerBox = new ComboBox<>();
        dimmerBox.getItems().setAll(GroupProfile.DimmerMode.values());
        dimmerBox.setValue(p.dimmerMode());

        ComboBox<Double> phaseBox = new ComboBox<>();
        phaseBox.getItems().setAll(0.0, 90.0, 180.0);
        phaseBox.setValue(p.phaseOffsetDeg());

        CheckBox invPan = createStyledCheckBox("Pan", p.invertPan());
        CheckBox invTilt = createStyledCheckBox("Tilt", p.invertTilt());
        CheckBox allowStrobe = createStyledCheckBox("Strobe", p.allowStrobe());

        HBox controlsBox = new HBox(8, colorBox, dimmerBox, phaseBox, invPan, invTilt, allowStrobe);
        controlsBox.setAlignment(Pos.CENTER_LEFT);
        controlsBox.setDisable(!group.isSound2LightEnabled());

        enabledBox.setOnAction(e -> {
            boolean active = enabledBox.isSelected();
            group.setSound2LightEnabled(active);
            controlsBox.setDisable(!active);
            nameLbl.setOpacity(active ? 1.0 : 0.45);
        });
        nameLbl.setOpacity(group.isSound2LightEnabled() ? 1.0 : 0.45);

        Runnable saveProfile = () -> group.setSound2LightProfile(new GroupProfile(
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

        HBox row = new HBox(8, enabledBox, nameLbl, controlsBox);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(6, 8, 6, 8));
        row.setStyle("-fx-background-color: #27272A; -fx-background-radius: 4;");
        return row;
    }

    private static Region createDivider() {
        Region divider = new Region();
        divider.setPrefHeight(1);
        divider.setMinHeight(1);
        divider.setMaxHeight(1);
        divider.setStyle("-fx-background-color: #27272A;");
        return divider;
    }

    private static CheckBox createStyledCheckBox(String text, boolean selected) {
        CheckBox cb = new CheckBox(text);
        cb.setSelected(selected);
        cb.setStyle("-fx-text-fill: #E4E4E7; -fx-font-size: 11px;");
        return cb;
    }

    private static ProgressBar createMeterBar() {
        ProgressBar bar = new ProgressBar(0);
        bar.setMaxWidth(Double.MAX_VALUE);
        bar.setPrefHeight(8);
        bar.setStyle("-fx-accent: #38BDF8;");
        HBox.setHgrow(bar, Priority.ALWAYS);
        return bar;
    }

    private static HBox createMeterRow(String labelText, ProgressBar bar) {
        Label lbl = new Label(labelText);
        lbl.setMinWidth(42);
        lbl.setStyle("-fx-font-size: 11px; -fx-text-fill: #9CA3AF;");
        HBox row = new HBox(8, lbl, bar);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private void close(Runnable onClose) {
        meterTimer.stop();
        if (onClose != null) {
            onClose.run();
        }
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }
}
