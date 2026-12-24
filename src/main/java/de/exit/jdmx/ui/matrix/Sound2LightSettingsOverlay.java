package de.exit.jdmx.ui.matrix;

import de.exit.jdmx.core.model.ExplorerItem;
import de.exit.jdmx.service.Sound2LightService;
import de.exit.jdmx.ui.icon.LucideIcon;
import de.exit.jdmx.ui.theme.StudioTheme;
import de.exit.sound2light.api.EnergyThresholds;
import de.exit.sound2light.api.EngineDiagnostics;
import de.exit.sound2light.api.GroupProfile;
import de.exit.sound2light.director.ShowDirector;
import javafx.animation.AnimationTimer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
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
        setMinWidth(740);
        setPrefWidth(780);
        setMaxWidth(820);
        setMaxHeight(Region.USE_PREF_SIZE);

        // 1. Header (exakt wie RenameItemDialog)
        HBox header = buildHeader(onClose);

        // 1b. Tab-Leiste (Übersicht / Schwellwerte)
        Button tabOverviewBtn = createTabButton("Übersicht", "audio-lines");
        Button tabThresholdsBtn = createTabButton("Schwellwerte", "sliders");
        HBox tabBar = new HBox(6, tabOverviewBtn, tabThresholdsBtn);
        tabBar.setAlignment(Pos.CENTER_LEFT);
        tabBar.setPadding(new Insets(0, 0, 2, 0));

        // 2. Audioquelle + Input-Gain
        VBox audioSection = new VBox(8);
        Label audioLabel = new Label("Audioquelle");
        audioLabel.setStyle("-fx-text-fill: #9CA3AF; -fx-font-size: 12px; -fx-font-weight: bold;");
        ComboBox<String> audioBox = new ComboBox<>();
        audioBox.setMaxWidth(Double.MAX_VALUE);
        audioBox.getItems().setAll(sound2LightService.listAudioSources());
        audioBox.setValue(sound2LightService.getSelectedAudioSource());
        audioBox.setOnAction(e -> sound2LightService.setSelectedAudioSource(audioBox.getValue()));

        Label gainTitle = new Label("Gain");
        gainTitle.setMinWidth(42);
        gainTitle.setStyle("-fx-text-fill: #9CA3AF; -fx-font-size: 12px; -fx-font-weight: bold;");
        javafx.scene.control.Slider gainSlider = new javafx.scene.control.Slider(0.1, 6.0, sound2LightService.getInputGain());
        gainSlider.setBlockIncrement(0.1);
        gainSlider.setMajorTickUnit(1.0);
        gainSlider.setMinorTickCount(9);
        gainSlider.setSnapToTicks(false);
        HBox.setHgrow(gainSlider, Priority.ALWAYS);
        Label gainValueLabel = new Label(String.format(java.util.Locale.ROOT, "%.1f×", sound2LightService.getInputGain()));
        gainValueLabel.setMinWidth(44);
        gainValueLabel.setAlignment(Pos.CENTER_RIGHT);
        gainValueLabel.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #38BDF8; -fx-font-family: 'Consolas', 'Monospaced', monospace;");
        gainSlider.valueProperty().addListener((obs, oldV, newV) -> {
            double snapped = Math.round(newV.doubleValue() * 10.0) / 10.0;
            sound2LightService.setInputGain(snapped);
            gainValueLabel.setText(String.format(java.util.Locale.ROOT, "%.1f×", snapped));
        });
        HBox gainRow = new HBox(10, gainTitle, gainSlider, gainValueLabel);
        gainRow.setAlignment(Pos.CENTER_LEFT);

        audioSection.getChildren().addAll(audioLabel, audioBox, gainRow);

        // 3. Divider
        Region div1 = createDivider();

        // 4. Live-Analyse (24-Band-Spektrum-Canvas + kompakte Diagnose-Zeile)
        Label spectrumTitle = new Label("Spektrum");
        spectrumTitle.setStyle("-fx-text-fill: #9CA3AF; -fx-font-size: 12px; -fx-font-weight: bold;");

        Canvas spectrumCanvas = new Canvas(736, 112);
        VBox spectrumFrame = new VBox(spectrumCanvas);
        spectrumFrame.setStyle("-fx-background-color: #121212; -fx-background-radius: 4; -fx-border-color: #27272A; -fx-border-radius: 4; -fx-border-width: 1;");
        spectrumFrame.setPadding(new Insets(4));

        Circle beatDot = new Circle(4.5, Color.web("#3F3F46"));
        Label bpmBeatLabel = new Label("-- BPM · Beat 0/4");
        bpmBeatLabel.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #E4E4E7;");

        Label statusLabel = new Label("QUIET");
        statusLabel.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #38BDF8;");

        Region diagSpacer = new Region();
        HBox.setHgrow(diagSpacer, Priority.ALWAYS);

        Label bandsLabel = new Label("Sub 0.00  Kick 0.00  Mid 0.00  High 0.00  E 0.00");
        bandsLabel.setStyle("-fx-font-size: 11px; -fx-font-family: 'Consolas', 'Monospaced', monospace; -fx-text-fill: #9CA3AF;");

        HBox diagRow = new HBox(8, beatDot, bpmBeatLabel, new Label("·"), statusLabel, diagSpacer, bandsLabel);
        diagRow.setAlignment(Pos.CENTER_LEFT);
        diagRow.setPadding(new Insets(4, 8, 2, 8));

        Label subBeatLabel = new Label("Sub-Beat: LOW (0.0/s)");
        subBeatLabel.setStyle("-fx-font-size: 11px; -fx-font-family: 'Consolas', 'Monospaced', monospace; -fx-text-fill: #9CA3AF;");
        HBox subBeatRow = new HBox(8, subBeatLabel);
        subBeatRow.setAlignment(Pos.CENTER_LEFT);
        subBeatRow.setPadding(new Insets(0, 8, 4, 8));

        VBox diagBox = new VBox(2, diagRow, subBeatRow);
        diagBox.setStyle("-fx-background-color: #18181B; -fx-background-radius: 4; -fx-border-color: #27272A; -fx-border-radius: 4; -fx-border-width: 1;");

        VBox liveSection = new VBox(6, spectrumTitle, spectrumFrame, diagBox);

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

        // Tab 1: Übersicht
        VBox overviewTab = new VBox(12, audioSection, div1, liveSection, locksRow, div2, groupsSection);

        // Tab 2: Schwellwerte
        VBox thresholdsTab = buildThresholdsTab();
        thresholdsTab.setVisible(false);
        thresholdsTab.setManaged(false);

        StackPane tabContent = new StackPane(overviewTab, thresholdsTab);
        tabContent.setAlignment(Pos.TOP_LEFT);

        Runnable selectOverview = () -> {
            overviewTab.setVisible(true);
            overviewTab.setManaged(true);
            thresholdsTab.setVisible(false);
            thresholdsTab.setManaged(false);
            applyTabStyle(tabOverviewBtn, true);
            applyTabStyle(tabThresholdsBtn, false);
        };
        Runnable selectThresholds = () -> {
            overviewTab.setVisible(false);
            overviewTab.setManaged(false);
            thresholdsTab.setVisible(true);
            thresholdsTab.setManaged(true);
            applyTabStyle(tabOverviewBtn, false);
            applyTabStyle(tabThresholdsBtn, true);
        };
        tabOverviewBtn.setOnAction(e -> selectOverview.run());
        tabThresholdsBtn.setOnAction(e -> selectThresholds.run());
        selectOverview.run();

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

        getChildren().addAll(header, tabBar, createDivider(), tabContent, footer);

        addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                close(onClose);
                event.consume();
            }
        });

        this.meterTimer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                EngineDiagnostics d = sound2LightService.getDiagnostics();
                boolean active = sound2LightService.isEnabled() && d != null;
                drawSpectrum(spectrumCanvas, active ? d.spectrumBands() : null, active && d.beatActive(), active && d.impactDetected());
                if (active) {
                    beatDot.setFill(d.beatActive() ? Color.web("#EF4444") : Color.web("#3F3F46"));
                    String bpmTxt = d.bpm() > 0 ? Math.round(d.bpm()) + " BPM" : "-- BPM";
                    bpmBeatLabel.setText(bpmTxt + " · Beat " + d.beatInBar() + "/4");

                    ShowDirector.EnergyMood mood = sound2LightService.getCurrentMood();
                    String moodName = mood != null ? mood.name() : "QUIET";
                    String moodColor = switch (mood != null ? mood : ShowDirector.EnergyMood.QUIET) {
                        case QUIET -> "#71717A";
                        case VOCAL_SYNTH -> "#A78BFA";
                        case KICK_BASS -> "#38BDF8";
                        case BUILD_UP -> "#F59E0B";
                        case GROOVE -> "#10B981";
                        case PEAK -> "#EF4444";
                    };
                    if (d.silent()) {
                        statusLabel.setText("SILENT");
                        statusLabel.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #71717A;");
                    } else if (d.impactDetected()) {
                        statusLabel.setText("IMPACT · " + moodName);
                        statusLabel.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #EF4444;");
                    } else {
                        statusLabel.setText(moodName);
                        statusLabel.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: " + moodColor + ";");
                    }

                    bandsLabel.setText(String.format(java.util.Locale.ROOT,
                            "Sub %.2f  Kick %.2f  Mid %.2f  High %.2f  E %.2f",
                            d.subBass(), d.kick(), d.mid(), d.high(), d.overallEnergy()));
                    String subBeatName = d.subBeatRate() != null ? d.subBeatRate().name() : "LOW";
                    subBeatLabel.setText(String.format(java.util.Locale.ROOT,
                            "Sub-Beat: %s (%.1f/s)", subBeatName, d.onsetDensity()));
                } else {
                    beatDot.setFill(Color.web("#3F3F46"));
                    bpmBeatLabel.setText("-- BPM · Beat 0/4");
                    statusLabel.setText("INAKTIV");
                    statusLabel.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #71717A;");
                    bandsLabel.setText("Sub 0.00  Kick 0.00  Mid 0.00  High 0.00  E 0.00");
                    subBeatLabel.setText("Sub-Beat: LOW (0.0/s)");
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

    private Button createTabButton(String text, String iconName) {
        Button btn = new Button(text);
        btn.setGraphic(new LucideIcon(iconName, 14, Color.web("#9CA3AF")));
        btn.setGraphicTextGap(7);
        btn.setPrefHeight(30);
        btn.setPadding(new Insets(0, 12, 0, 12));
        return btn;
    }

    private void applyTabStyle(Button btn, boolean active) {
        if (active) {
            btn.setStyle("-fx-background-color: #27272A; -fx-text-fill: #F9FAFB; -fx-font-size: 12px; -fx-font-weight: bold; "
                    + "-fx-background-radius: 4; -fx-border-color: #38BDF8; -fx-border-radius: 4; -fx-border-width: 1; -fx-cursor: hand;");
            if (btn.getGraphic() instanceof LucideIcon li) {
                li.setColor(Color.web("#38BDF8"));
            }
        } else {
            btn.setStyle("-fx-background-color: transparent; -fx-text-fill: #9CA3AF; -fx-font-size: 12px; -fx-font-weight: normal; "
                    + "-fx-background-radius: 4; -fx-border-color: #27272A; -fx-border-radius: 4; -fx-border-width: 1; -fx-cursor: hand;");
            if (btn.getGraphic() instanceof LucideIcon li) {
                li.setColor(Color.web("#9CA3AF"));
            }
        }
    }

    private VBox buildThresholdsTab() {
        EnergyThresholds initial = sound2LightService.getEnergyThresholds();
        boolean[] updating = {false};

        ThresholdRow quietRow = createThresholdRow("Quiet Max", 0.05, 0.40, initial.quietMax());
        ThresholdRow kickMinRow = createThresholdRow("Kick Min Peak", 0.10, 0.70, initial.kickMinPeak());
        ThresholdRow kickMidRow = createThresholdRow("Kick/Mid Ratio", 1.00, 3.00, initial.kickToMidRatio());
        ThresholdRow peakMinRow = createThresholdRow("Peak Min Energy", 0.30, 0.90, initial.peakMinEnergy());
        ThresholdRow peakRelRow = createThresholdRow("Peak Rel. Faktor", 1.05, 2.00, initial.peakRelativeRatio());

        Runnable pushThresholds = () -> {
            if (updating[0]) {
                return;
            }
            EnergyThresholds next = new EnergyThresholds(
                    round2(quietRow.slider().getValue()),
                    round2(kickMinRow.slider().getValue()),
                    round2(kickMidRow.slider().getValue()),
                    round2(peakMinRow.slider().getValue()),
                    round2(peakRelRow.slider().getValue())
            );
            sound2LightService.setEnergyThresholds(next);
        };

        for (ThresholdRow row : List.of(quietRow, kickMinRow, kickMidRow, peakMinRow, peakRelRow)) {
            row.slider().valueProperty().addListener((obs, oldV, newV) -> {
                double val = round2(newV.doubleValue());
                row.valueLabel().setText(String.format(java.util.Locale.ROOT, "%.2f", val));
                pushThresholds.run();
            });
        }

        Button btnReset = new Button("Zurücksetzen");
        btnReset.getStyleClass().add("settings-btn-secondary");
        btnReset.setGraphic(new LucideIcon("rotate-ccw", 14, Color.web("#9CA3AF")));
        btnReset.setPrefHeight(30);
        btnReset.setOnAction(e -> {
            updating[0] = true;
            try {
                sound2LightService.resetEnergyThresholds();
                EnergyThresholds d = EnergyThresholds.defaults();
                setRowValue(quietRow, d.quietMax());
                setRowValue(kickMinRow, d.kickMinPeak());
                setRowValue(kickMidRow, d.kickToMidRatio());
                setRowValue(peakMinRow, d.peakMinEnergy());
                setRowValue(peakRelRow, d.peakRelativeRatio());
            } finally {
                updating[0] = false;
            }
        });

        HBox resetRow = new HBox(btnReset);
        resetRow.setAlignment(Pos.CENTER_RIGHT);
        resetRow.setPadding(new Insets(6, 0, 0, 0));

        VBox card = new VBox(12,
                quietRow.container(),
                kickMinRow.container(),
                kickMidRow.container(),
                peakMinRow.container(),
                peakRelRow.container()
        );
        card.setPadding(new Insets(12));
        card.setStyle("-fx-background-color: #18181B; -fx-background-radius: 4; -fx-border-color: #27272A; -fx-border-radius: 4; -fx-border-width: 1;");

        VBox root = new VBox(10, card, resetRow);
        root.setPadding(new Insets(4, 0, 4, 0));
        return root;
    }

    private static ThresholdRow createThresholdRow(String labelText, double min, double max, double value) {
        Label title = new Label(labelText);
        title.setMinWidth(130);
        title.setStyle("-fx-text-fill: #E4E4E7; -fx-font-size: 12px; -fx-font-weight: bold;");

        double clamped = Math.max(min, Math.min(max, round2(value)));
        Slider slider = new Slider(min, max, clamped);
        slider.setBlockIncrement(0.01);
        slider.setSnapToTicks(false);
        HBox.setHgrow(slider, Priority.ALWAYS);

        Label valueLabel = new Label(String.format(java.util.Locale.ROOT, "%.2f", clamped));
        valueLabel.setMinWidth(48);
        valueLabel.setAlignment(Pos.CENTER_RIGHT);
        valueLabel.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #38BDF8; -fx-font-family: 'Consolas', 'Monospaced', monospace;");

        HBox row = new HBox(12, title, slider, valueLabel);
        row.setAlignment(Pos.CENTER_LEFT);
        return new ThresholdRow(row, slider, valueLabel);
    }

    private static void setRowValue(ThresholdRow row, double value) {
        double rounded = round2(value);
        row.slider().setValue(rounded);
        row.valueLabel().setText(String.format(java.util.Locale.ROOT, "%.2f", rounded));
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private record ThresholdRow(HBox container, Slider slider, Label valueLabel) {}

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
            javafx.scene.layout.GridPane tableHeader = createGroupTableGrid();
            tableHeader.setPadding(new Insets(6, 10, 6, 10));
            tableHeader.setStyle("-fx-background-color: #18181B; -fx-background-radius: 4 4 0 0;");

            tableHeader.add(createColumnHeader("Aktiv", Pos.CENTER), 0, 0);
            tableHeader.add(createColumnHeader("Gruppe", Pos.CENTER_LEFT), 1, 0);
            tableHeader.add(createColumnHeader("Farbe", Pos.CENTER_LEFT), 2, 0);
            tableHeader.add(createColumnHeader("Dimmer", Pos.CENTER_LEFT), 3, 0);
            tableHeader.add(createColumnHeader("Phase", Pos.CENTER_LEFT), 4, 0);
            tableHeader.add(createColumnHeader("Pan inv.", Pos.CENTER), 5, 0);
            tableHeader.add(createColumnHeader("Tilt inv.", Pos.CENTER), 6, 0);
            tableHeader.add(createColumnHeader("Strobe", Pos.CENTER), 7, 0);

            VBox groupsListBox = new VBox(1);
            groupsListBox.setStyle("-fx-background-color: #27272A;");
            for (int i = 0; i < groups.size(); i++) {
                groupsListBox.getChildren().add(createGroupProfileRow(groups.get(i), i));
            }

            ScrollPane groupsScroll = new ScrollPane(groupsListBox);
            groupsScroll.setFitToWidth(true);
            groupsScroll.setMaxHeight(190);
            groupsScroll.setStyle("-fx-background-color: transparent; -fx-background: #18181B; -fx-border-color: transparent;");

            VBox tableContainer = new VBox(0, tableHeader, createDivider(), groupsScroll);
            tableContainer.setStyle("-fx-background-color: #18181B; -fx-background-radius: 4; -fx-border-color: #27272A; -fx-border-radius: 4; -fx-border-width: 1;");
            section.getChildren().add(tableContainer);
        }

        return section;
    }

    private static javafx.scene.layout.GridPane createGroupTableGrid() {
        javafx.scene.layout.GridPane grid = new javafx.scene.layout.GridPane();
        grid.setHgap(8);
        grid.setAlignment(Pos.CENTER_LEFT);

        double[] widths = {42, 130, 108, 130, 82, 58, 58, 54};
        for (int i = 0; i < widths.length; i++) {
            javafx.scene.layout.ColumnConstraints cc = new javafx.scene.layout.ColumnConstraints();
            if (i == 1) {
                cc.setMinWidth(widths[i]);
                cc.setPrefWidth(widths[i]);
                cc.setHgrow(Priority.ALWAYS);
            } else {
                cc.setMinWidth(widths[i]);
                cc.setPrefWidth(widths[i]);
                cc.setMaxWidth(widths[i]);
            }
            if (i == 0 || i >= 5) {
                cc.setHalignment(javafx.geometry.HPos.CENTER);
            }
            grid.getColumnConstraints().add(cc);
        }
        return grid;
    }

    private static Label createColumnHeader(String text, Pos alignment) {
        Label lbl = new Label(text);
        lbl.setMaxWidth(Double.MAX_VALUE);
        lbl.setAlignment(alignment);
        lbl.setStyle("-fx-text-fill: #9CA3AF; -fx-font-size: 11px; -fx-font-weight: bold;");
        return lbl;
    }

    private javafx.scene.layout.GridPane createGroupProfileRow(ExplorerItem group, int rowIndex) {
        GroupProfile p = group.getSound2LightProfile();

        CheckBox enabledBox = createStyledCheckBox("", group.isSound2LightEnabled());
        enabledBox.setTooltip(new Tooltip("Gruppe aktiv / komplett ausschalten"));

        Label nameLbl = new Label(group.getName());
        nameLbl.setMaxWidth(Double.MAX_VALUE);
        nameLbl.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #E4E4E7;");
        nameLbl.setTooltip(new Tooltip(group.getName()));

        ComboBox<GroupProfile.ColorRole> colorBox = new ComboBox<>();
        colorBox.getItems().setAll(GroupProfile.ColorRole.values());
        colorBox.setValue(p.colorRole());
        colorBox.setMaxWidth(Double.MAX_VALUE);

        ComboBox<GroupProfile.DimmerMode> dimmerBox = new ComboBox<>();
        dimmerBox.getItems().setAll(GroupProfile.DimmerMode.values());
        dimmerBox.setValue(p.dimmerMode());
        dimmerBox.setMaxWidth(Double.MAX_VALUE);

        ComboBox<Double> phaseBox = new ComboBox<>();
        phaseBox.getItems().setAll(0.0, 90.0, 180.0);
        phaseBox.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(Double v) {
                return v != null ? Math.round(v) + "°" : "0°";
            }

            @Override
            public Double fromString(String s) {
                return s != null ? Double.parseDouble(s.replace("°", "").trim()) : 0.0;
            }
        });
        phaseBox.setValue(p.phaseOffsetDeg());
        phaseBox.setMaxWidth(Double.MAX_VALUE);

        CheckBox invPan = createStyledCheckBox("", p.invertPan());
        invPan.setTooltip(new Tooltip("Pan invertieren"));
        CheckBox invTilt = createStyledCheckBox("", p.invertTilt());
        invTilt.setTooltip(new Tooltip("Tilt invertieren"));
        CheckBox allowStrobe = createStyledCheckBox("", p.allowStrobe());
        allowStrobe.setTooltip(new Tooltip("Strobe erlaubt"));

        List<javafx.scene.Node> profileControls = List.of(colorBox, dimmerBox, phaseBox, invPan, invTilt, allowStrobe);
        boolean initiallyEnabled = group.isSound2LightEnabled();
        profileControls.forEach(c -> c.setDisable(!initiallyEnabled));
        nameLbl.setOpacity(initiallyEnabled ? 1.0 : 0.45);

        enabledBox.setOnAction(e -> {
            boolean active = enabledBox.isSelected();
            group.setSound2LightEnabled(active);
            profileControls.forEach(c -> c.setDisable(!active));
            nameLbl.setOpacity(active ? 1.0 : 0.45);
        });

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

        javafx.scene.layout.GridPane row = createGroupTableGrid();
        row.setPadding(new Insets(6, 10, 6, 10));
        String rowBg = (rowIndex % 2 == 0) ? "#1F1F23" : "#18181B";
        row.setStyle("-fx-background-color: " + rowBg + ";");

        row.add(enabledBox, 0, 0);
        row.add(nameLbl, 1, 0);
        row.add(colorBox, 2, 0);
        row.add(dimmerBox, 3, 0);
        row.add(phaseBox, 4, 0);
        row.add(invPan, 5, 0);
        row.add(invTilt, 6, 0);
        row.add(allowStrobe, 7, 0);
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

    private static void drawSpectrum(Canvas canvas, float[] bands, boolean beatActive, boolean impactDetected) {
        GraphicsContext gc = canvas.getGraphicsContext2D();
        double w = canvas.getWidth();
        double h = canvas.getHeight();
        gc.setFill(Color.web("#121212"));
        gc.fillRect(0, 0, w, h);

        // Dezente horizontale Rasterlinien
        gc.setStroke(Color.web("#27272A", 0.55));
        gc.setLineWidth(1);
        for (int g = 1; g <= 3; g++) {
            double gy = h - (h * g / 4.0);
            gc.strokeLine(0, gy, w, gy);
        }

        int count = (bands != null && bands.length > 0) ? bands.length : 24;
        double gap = 4.0;
        double barW = (w - gap * (count - 1)) / count;
        LinearGradient normalGrad = new LinearGradient(0, h, 0, 0, false, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#0284C7")),
                new Stop(0.75, Color.web("#38BDF8")),
                new Stop(1.0, Color.web("#7DD3FC")));
        LinearGradient impactGrad = new LinearGradient(0, h, 0, 0, false, CycleMethod.NO_CYCLE,
                new Stop(0.0, Color.web("#0284C7")),
                new Stop(0.6, Color.web("#F59E0B")),
                new Stop(1.0, Color.web("#EF4444")));

        for (int i = 0; i < count; i++) {
            double val = (bands != null && i < bands.length) ? clamp01(bands[i]) : 0.0;
            double barH = Math.max(2.0, val * (h - 6.0));
            double x = i * (barW + gap);
            double y = h - barH;
            gc.setFill(val > 0.02 ? (impactDetected || (beatActive && i < 6) ? impactGrad : normalGrad) : Color.web("#27272A"));
            gc.fillRoundRect(x, y, barW, barH, 3, 3);
        }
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
