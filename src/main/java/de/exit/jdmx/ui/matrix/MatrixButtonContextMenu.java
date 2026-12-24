package de.exit.jdmx.ui.matrix;

import de.exit.jdmx.core.i18n.I18n;
import de.exit.jdmx.ui.icon.LucideIcon;
import javafx.animation.PauseTransition;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Popup;
import javafx.stage.Window;
import javafx.util.Duration;

/**
 * Modernes Rechtsklick-Kontextmenü für Matrix-Buttons im Stil von {@code TimelineContextMenu}.
 * <p>
 * Zeigt den Eintrag <b>MIDI</b> mit einem beim Hover rechts daneben aufklappenden
 * Untermenü für <b>MIDI Learn</b> inklusive Record-Status, grünem Erfolgs-Haken
 * und automatischem Schließen nach 500 ms.
 * </p>
 */
public class MatrixButtonContextMenu extends Popup {

    /**
     * Darstellungsmodus des Kontextmenüs.
     */
    public enum Mode {
        EMPTY_SLOT,
        BUTTON,
        FADER,
        SOUND2LIGHT
    }

    private final VBox mainContainer;
    private final HBox faderRow;
    private final Label faderText;
    private final HBox encoderRow;
    private final HBox sound2LightRow;
    private final HBox sound2LightSettingsRow;
    private final HBox toggleModeRow;
    private final StackPane toggleIconHolder;
    private final Label encoderText;
    private final Region faderDivider;
    private final HBox midiRow;
    private final Region deleteDivider;
    private final HBox deleteRow;
    private final Popup subPopup = new Popup();
    private final VBox subContainer;
    private final HBox midiLearnRow;
    private final StackPane learnIconHolder;
    private final Label learnLabel;
    private final HBox midiInvertRow;
    private final StackPane invertIconHolder;
    private final Label invertLabel;
    private final HBox motorFaderRow;
    private final StackPane motorIconHolder;
    private final Label motorLabel;

    private Runnable onCreateFaderRequested;
    private Runnable onCreateEncoderRequested;
    private Runnable onAddSound2LightRequested;
    private Runnable onSound2LightSettingsRequested;
    private java.util.function.Consumer<Boolean> onToggleModeToggled;
    private boolean toggleModeEnabled = false;
    private Runnable onMidiLearnRequested;
    private Runnable onMidiInvertToggled;
    private java.util.function.Consumer<Boolean> onMotorFaderToggled;
    private Runnable onLearnCancelled;
    private Runnable onDeleteRequested;
    private boolean faderCreateEnabled = true;
    private boolean sound2LightCreateEnabled = true;
    private boolean motorFaderEnabled = false;
    private boolean isLearning = false;
    private Window ownerWindow;
    private final Tooltip faderDisabledTooltip;

    /**
     * Erstellt ein neues {@link MatrixButtonContextMenu}.
     */
    public MatrixButtonContextMenu() {
        setAutoHide(true);
        setHideOnEscape(true);

        // 1. Hauptmenü (Eintrag: MIDI >)
        this.mainContainer = new VBox(2);
        mainContainer.getStyleClass().add("timeline-context-menu");
        mainContainer.setStyle(
                "-fx-background-color: #1E1E1E;" +
                "-fx-border-color: #383838;" +
                "-fx-border-width: 1px;" +
                "-fx-background-radius: 8px;" +
                "-fx-border-radius: 8px;" +
                "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.45), 14, 0, 0, 4);"
        );
        mainContainer.setPadding(new Insets(6));
        mainContainer.setMinWidth(160);

        // 0. Eintrag: Fader erstellen / Zu Fader umwandeln
        this.faderDisabledTooltip = new Tooltip(I18n.get("matrix.ctx.fader_top_row_disabled"));
        this.faderRow = new HBox(10);
        faderRow.getStyleClass().add("timeline-context-item");
        faderRow.setAlignment(Pos.CENTER_LEFT);
        faderRow.setPadding(new Insets(7, 10, 7, 10));
        LucideIcon faderIcon = new LucideIcon("sliders", 14, Color.web("#9CA3AF"));
        this.faderText = new Label(I18n.get("matrix.ctx.create_fader"));
        faderText.getStyleClass().add("timeline-context-label");
        faderRow.getChildren().addAll(faderIcon, faderText);
        faderRow.setOnMouseEntered(e -> subPopup.hide());
        faderRow.setOnMouseClicked(e -> {
            if (faderCreateEnabled) {
                subPopup.hide();
                hide();
                if (onCreateFaderRequested != null) {
                    onCreateFaderRequested.run();
                }
            }
            e.consume();
        });

        // 0b. Eintrag: Encoder erstellen (1x1)
        this.encoderRow = new HBox(10);
        encoderRow.getStyleClass().add("timeline-context-item");
        encoderRow.setAlignment(Pos.CENTER_LEFT);
        encoderRow.setPadding(new Insets(7, 10, 7, 10));
        LucideIcon encoderIcon = new LucideIcon("disc", 14, Color.web("#9CA3AF"));
        this.encoderText = new Label(I18n.get("matrix.ctx.create_encoder"));
        encoderText.getStyleClass().add("timeline-context-label");
        encoderRow.getChildren().addAll(encoderIcon, encoderText);
        encoderRow.setOnMouseEntered(e -> subPopup.hide());
        encoderRow.setOnMouseClicked(e -> {
            subPopup.hide();
            hide();
            if (onCreateEncoderRequested != null) {
                onCreateEncoderRequested.run();
            }
            e.consume();
        });

        this.sound2LightRow = new HBox(10);
        sound2LightRow.getStyleClass().add("timeline-context-item");
        sound2LightRow.setAlignment(Pos.CENTER_LEFT);
        sound2LightRow.setPadding(new Insets(7, 10, 7, 10));
        LucideIcon sound2LightIcon = new LucideIcon("audio-lines", 14, Color.web("#9CA3AF"));
        Label sound2LightText = new Label(I18n.get("matrix.ctx.add_sound2light"));
        sound2LightText.getStyleClass().add("timeline-context-label");
        sound2LightRow.getChildren().addAll(sound2LightIcon, sound2LightText);
        sound2LightRow.setOnMouseEntered(e -> subPopup.hide());
        sound2LightRow.setOnMouseClicked(e -> {
            if (!sound2LightCreateEnabled) {
                e.consume();
                return;
            }
            subPopup.hide();
            hide();
            if (onAddSound2LightRequested != null) {
                onAddSound2LightRequested.run();
            }
            e.consume();
        });

        this.faderDivider = new Region();
        faderDivider.setPrefHeight(1);
        faderDivider.setMinHeight(1);
        faderDivider.setMaxHeight(1);
        faderDivider.setStyle("-fx-background-color: #2E2E2E;");

        this.sound2LightSettingsRow = new HBox(10);
        sound2LightSettingsRow.getStyleClass().add("timeline-context-item");
        sound2LightSettingsRow.setAlignment(Pos.CENTER_LEFT);
        sound2LightSettingsRow.setPadding(new Insets(7, 10, 7, 10));
        LucideIcon s2lSettingsIcon = new LucideIcon("settings", 14, Color.web("#38BDF8"));
        Label s2lSettingsText = new Label(I18n.get("matrix.ctx.sound2light_settings"));
        s2lSettingsText.getStyleClass().add("timeline-context-label");
        sound2LightSettingsRow.getChildren().addAll(s2lSettingsIcon, s2lSettingsText);
        sound2LightSettingsRow.setOnMouseEntered(e -> subPopup.hide());
        sound2LightSettingsRow.setOnMouseClicked(e -> {
            subPopup.hide();
            hide();
            if (onSound2LightSettingsRequested != null) {
                onSound2LightSettingsRequested.run();
            }
            e.consume();
        });

        this.toggleModeRow = new HBox(10);
        toggleModeRow.getStyleClass().add("timeline-context-item");
        toggleModeRow.setAlignment(Pos.CENTER_LEFT);
        toggleModeRow.setPadding(new Insets(7, 10, 7, 10));
        this.toggleIconHolder = new StackPane();
        toggleIconHolder.setMinSize(14, 14);
        toggleIconHolder.setMaxSize(14, 14);
        updateToggleModeIcon();
        Label toggleText = new Label(I18n.get("matrix.ctx.toggle_mode"));
        toggleText.getStyleClass().add("timeline-context-label");
        toggleModeRow.getChildren().addAll(toggleIconHolder, toggleText);
        toggleModeRow.setOnMouseEntered(e -> subPopup.hide());
        toggleModeRow.setOnMouseClicked(e -> {
            toggleModeEnabled = !toggleModeEnabled;
            updateToggleModeIcon();
            subPopup.hide();
            hide();
            if (onToggleModeToggled != null) {
                onToggleModeToggled.accept(toggleModeEnabled);
            }
            e.consume();
        });

        this.midiRow = new HBox(10);
        midiRow.getStyleClass().add("timeline-context-item");
        midiRow.setAlignment(Pos.CENTER_LEFT);
        midiRow.setPadding(new Insets(7, 10, 7, 10));

        LucideIcon midiIcon = new LucideIcon("sliders", 14, Color.web("#9CA3AF"));
        Label midiText = new Label("MIDI");
        midiText.getStyleClass().add("timeline-context-label");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        LucideIcon arrowIcon = new LucideIcon("chevron-right", 13, Color.web("#9CA3AF"));

        midiRow.getChildren().addAll(midiIcon, midiText, spacer, arrowIcon);

        this.deleteDivider = new Region();
        deleteDivider.setPrefHeight(1);
        deleteDivider.setMinHeight(1);
        deleteDivider.setMaxHeight(1);
        deleteDivider.setStyle("-fx-background-color: #2E2E2E;");

        this.deleteRow = new HBox(10);
        deleteRow.getStyleClass().add("timeline-context-item");
        deleteRow.setAlignment(Pos.CENTER_LEFT);
        deleteRow.setPadding(new Insets(7, 10, 7, 10));
        LucideIcon deleteIcon = new LucideIcon("trash-2", 14, Color.web("#EF4444"));
        Label deleteText = new Label(I18n.get("matrix.ctx.delete"));
        deleteText.getStyleClass().add("timeline-context-label");
        deleteText.setStyle("-fx-text-fill: #EF4444;");
        deleteRow.getChildren().addAll(deleteIcon, deleteText);
        deleteRow.setOnMouseEntered(e -> subPopup.hide());
        deleteRow.setOnMouseClicked(e -> {
            subPopup.hide();
            hide();
            if (onDeleteRequested != null) {
                onDeleteRequested.run();
            }
            e.consume();
        });

        mainContainer.getChildren().addAll(faderRow, encoderRow, sound2LightRow, faderDivider, sound2LightSettingsRow, toggleModeRow, midiRow, deleteDivider, deleteRow);
        getContent().add(mainContainer);

        // 2. Zweites Dropdown rechts daneben (Eintrag: MIDI Learn)
        subPopup.setAutoHide(false);
        subPopup.setHideOnEscape(true);

        this.subContainer = new VBox(2);
        subContainer.getStyleClass().add("timeline-context-menu");
        subContainer.setStyle(
                "-fx-background-color: #1E1E1E;" +
                "-fx-border-color: #383838;" +
                "-fx-border-width: 1px;" +
                "-fx-background-radius: 8px;" +
                "-fx-border-radius: 8px;" +
                "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.45), 14, 0, 0, 4);"
        );
        subContainer.setPadding(new Insets(6));
        subContainer.setMinWidth(170);

        this.midiLearnRow = new HBox(10);
        midiLearnRow.getStyleClass().add("timeline-context-item");
        midiLearnRow.setAlignment(Pos.CENTER_LEFT);
        midiLearnRow.setPadding(new Insets(7, 10, 7, 10));

        this.learnIconHolder = new StackPane();
        learnIconHolder.setPrefSize(16, 16);
        learnIconHolder.getChildren().setAll(new LucideIcon("disc", 13, Color.web("#9CA3AF")));

        this.learnLabel = new Label("MIDI Learn");
        learnLabel.getStyleClass().add("timeline-context-label");

        midiLearnRow.getChildren().addAll(learnIconHolder, learnLabel);

        this.midiInvertRow = new HBox(10);
        midiInvertRow.getStyleClass().add("timeline-context-item");
        midiInvertRow.setAlignment(Pos.CENTER_LEFT);
        midiInvertRow.setPadding(new Insets(7, 10, 7, 10));

        this.invertIconHolder = new StackPane();
        invertIconHolder.setPrefSize(16, 16);
        invertIconHolder.getChildren().setAll(new LucideIcon("arrow-up-down", 13, Color.web("#9CA3AF")));

        this.invertLabel = new Label(I18n.get("matrix.ctx.midi_invert"));
        invertLabel.getStyleClass().add("timeline-context-label");

        midiInvertRow.getChildren().addAll(invertIconHolder, invertLabel);

        this.motorFaderRow = new HBox(10);
        motorFaderRow.getStyleClass().add("timeline-context-item");
        motorFaderRow.setAlignment(Pos.CENTER_LEFT);
        motorFaderRow.setPadding(new Insets(7, 10, 7, 10));

        this.motorIconHolder = new StackPane();
        motorIconHolder.setPrefSize(16, 16);
        motorIconHolder.getChildren().setAll(new LucideIcon("circle", 13, Color.web("#9CA3AF")));

        this.motorLabel = new Label(I18n.get("matrix.ctx.motor_fader"));
        motorLabel.getStyleClass().add("timeline-context-label");
        motorFaderRow.getChildren().addAll(motorIconHolder, motorLabel);

        motorFaderRow.setOnMouseClicked(e -> {
            motorFaderEnabled = !motorFaderEnabled;
            updateMotorFaderIcon();
            if (onMotorFaderToggled != null) {
                onMotorFaderToggled.accept(motorFaderEnabled);
            }
            e.consume();
        });

        subContainer.getChildren().addAll(midiLearnRow, midiInvertRow, motorFaderRow);
        subPopup.getContent().add(subContainer);

        // Hover auf MIDI öffnet das zweite Dropdown rechts daneben
        midiRow.setOnMouseEntered(e -> showSubMenu());

        // Klick auf MIDI Learn startet Record-Modus (nochmaliger Klick bricht ab und schließt)
        midiLearnRow.setOnMouseClicked(e -> {
            if (!isLearning) {
                startLearnState();
                if (onMidiLearnRequested != null) {
                    onMidiLearnRequested.run();
                }
            } else {
                isLearning = false;
                if (onLearnCancelled != null) {
                    onLearnCancelled.run();
                }
                subPopup.hide();
                hide();
            }
            e.consume();
        });

        midiInvertRow.setOnMouseClicked(e -> {
            if (onMidiInvertToggled != null) {
                onMidiInvertToggled.run();
            }
            e.consume();
        });

        setOnHidden(e -> {
            subPopup.hide();
            if (isLearning) {
                isLearning = false;
                if (onLearnCancelled != null) {
                    onLearnCancelled.run();
                }
            }
        });
    }

    /**
     * Zeigt das Kontextmenü an der angegebenen Bildschirmposition an.
     *
     * @param owner   das Besitzer-Fenster
     * @param screenX X-Koordinate auf dem Bildschirm
     * @param screenY Y-Koordinate auf dem Bildschirm
     */
    public void showMenu(Window owner, double screenX, double screenY) {
        this.ownerWindow = owner;
        resetLearnState();
        setAutoHide(true);
        show(owner, screenX, screenY);
    }

    private void showSubMenu() {
        if (ownerWindow == null || !isShowing()) {
            return;
        }
        if (!subPopup.isShowing()) {
            Bounds bounds = midiRow.localToScreen(midiRow.getBoundsInLocal());
            if (bounds != null) {
                subPopup.show(ownerWindow, bounds.getMaxX() + 6, bounds.getMinY() - 6);
            }
        }
    }

    private void resetLearnState() {
        isLearning = false;
        learnIconHolder.getChildren().setAll(new LucideIcon("disc", 13, Color.web("#9CA3AF")));
        learnLabel.setText("MIDI Learn");
    }

    private void startLearnState() {
        isLearning = true;
        setAutoHide(true);
        learnIconHolder.getChildren().setAll(new LucideIcon("disc", 13, Color.web("#EF4444")));
        learnLabel.setText("Record...");
    }

    /**
     * Zeigt den grünen Erfolgs-Haken an und schließt beide Menüs nach 500 ms automatisch.
     */
    public void markMidiLearned() {
        isLearning = false;
        learnIconHolder.getChildren().setAll(new LucideIcon("check", 14, Color.web("#10B981")));
        learnLabel.setText("MIDI Learn");

        PauseTransition delay = new PauseTransition(Duration.millis(500));
        delay.setOnFinished(e -> {
            subPopup.hide();
            hide();
            setAutoHide(true);
        });
        delay.play();
    }

    /**
     * Setzt den Callback, der beim Klick auf "MIDI Learn" ausgeführt wird.
     *
     * @param callback der Callback
     */
    public void setOnMidiLearnRequested(Runnable callback) {
        this.onMidiLearnRequested = callback;
    }

    /**
     * Setzt den Callback, der beim Umschalten von "Invertieren" im MIDI-Untermenü ausgeführt wird.
     *
     * @param callback der Callback
     */
    public void setOnMidiInvertToggled(Runnable callback) {
        this.onMidiInvertToggled = callback;
    }

    /**
     * Aktualisiert die visuelle Markierung des Invertieren-Eintrags im MIDI-Untermenü.
     *
     * @param inverted {@code true}, wenn MIDI-CC für dieses Control invertiert ist
     */
    public void setMidiInverted(boolean inverted) {
        invertLabel.setText(I18n.get("matrix.ctx.midi_invert"));
        if (inverted) {
            invertIconHolder.getChildren().setAll(new LucideIcon("check", 13, Color.web("#38BDF8")));
            invertLabel.setStyle("-fx-text-fill: #38BDF8;");
        } else {
            invertIconHolder.getChildren().setAll(new LucideIcon("arrow-up-down", 13, Color.web("#9CA3AF")));
            invertLabel.setStyle("");
        }
    }

    /**
     * Setzt den Callback, der beim Abbrechen von MIDI Learn ausgeführt wird.
     *
     * @param callback der Callback
     */
    public void setOnLearnCancelled(Runnable callback) {
        this.onLearnCancelled = callback;
    }

    /**
     * Konfiguriert den Darstellungsmodus des Kontextmenüs.
     *
     * @param mode der gewünschte {@link Mode}
     */
    public void setMode(Mode mode) {
        boolean showFader = mode == Mode.EMPTY_SLOT || mode == Mode.BUTTON;
        boolean showS2lSettings = mode == Mode.SOUND2LIGHT;
        boolean showToggle = mode == Mode.BUTTON;
        boolean showMidi = mode == Mode.BUTTON || mode == Mode.FADER;
        boolean showDelete = mode == Mode.BUTTON || mode == Mode.FADER || mode == Mode.SOUND2LIGHT;

        faderText.setText(mode == Mode.BUTTON
                ? I18n.get("matrix.ctx.convert_to_fader")
                : I18n.get("matrix.ctx.create_fader"));

        faderRow.setVisible(showFader);
        faderRow.setManaged(showFader);
        encoderRow.setVisible(showFader);
        encoderRow.setManaged(showFader);
        sound2LightRow.setVisible(showFader);
        sound2LightRow.setManaged(showFader);
        faderDivider.setVisible(showFader && (showMidi || showToggle));
        faderDivider.setManaged(showFader && (showMidi || showToggle));

        sound2LightSettingsRow.setVisible(showS2lSettings);
        sound2LightSettingsRow.setManaged(showS2lSettings);

        toggleModeRow.setVisible(showToggle);
        toggleModeRow.setManaged(showToggle);

        midiRow.setVisible(showMidi);
        midiRow.setManaged(showMidi);
        boolean showInvert = mode == Mode.FADER;
        midiInvertRow.setVisible(showInvert);
        midiInvertRow.setManaged(showInvert);
        deleteDivider.setVisible((showMidi || showS2lSettings) && showDelete);
        deleteDivider.setManaged((showMidi || showS2lSettings) && showDelete);

        deleteRow.setVisible(showDelete);
        deleteRow.setManaged(showDelete);

        boolean showMotor = mode == Mode.FADER;
        motorFaderRow.setVisible(showMotor);
        motorFaderRow.setManaged(showMotor);
    }

    private void updateToggleModeIcon() {
        if (toggleModeEnabled) {
            toggleIconHolder.getChildren().setAll(new LucideIcon("toggle-right", 14, Color.web("#10B981")));
        } else {
            toggleIconHolder.getChildren().setAll(new LucideIcon("toggle-left", 14, Color.web("#9CA3AF")));
        }
    }

    /**
     * Setzt den aktuellen Toggle-Modus-Status für den Button-Kontextmenü-Eintrag.
     *
     * @param enabled {@code true}, wenn Toggle aktiv ist; {@code false} für Hold/Flash
     */
    public void setToggleModeEnabled(boolean enabled) {
        this.toggleModeEnabled = enabled;
        updateToggleModeIcon();
    }

    /**
     * Setzt den Callback beim Umschalten des Toggle-Modus im Kontextmenü.
     *
     * @param callback Callback mit neuem Toggle-Zustand
     */
    public void setOnToggleModeToggled(java.util.function.Consumer<Boolean> callback) {
        this.onToggleModeToggled = callback;
    }

    /**
     * Setzt den Callback für „Sound2Light-Einstellungen“ im Kontextmenü.
     *
     * @param callback Aktion beim Klick auf „Sound2Light-Einstellungen“
     */
    public void setOnSound2LightSettingsRequested(Runnable callback) {
        this.onSound2LightSettingsRequested = callback;
    }

    private void updateMotorFaderIcon() {
        if (motorFaderEnabled) {
            motorIconHolder.getChildren().setAll(new LucideIcon("toggle-right", 14, Color.web("#10B981")));
        } else {
            motorIconHolder.getChildren().setAll(new LucideIcon("toggle-left", 14, Color.web("#9CA3AF")));
        }
    }

    /**
     * Setzt den aktuellen Status der Motor-Fader-Option.
     *
     * @param enabled {@code true}, wenn Motor-Fader aktiv ist
     */
    public void setMotorFaderEnabled(boolean enabled) {
        this.motorFaderEnabled = enabled;
        updateMotorFaderIcon();
    }

    /**
     * Setzt den Callback beim Umschalten von "Motor-Fader".
     *
     * @param callback Callback mit neuem Zustand
     */
    public void setOnMotorFaderToggled(java.util.function.Consumer<Boolean> callback) {
        this.onMotorFaderToggled = callback;
    }

    /**
     * Aktiviert oder deaktiviert den Fader-Erstellen-Eintrag (z. B. in der obersten Reihe).
     *
     * @param enabled {@code true}, wenn ein Fader nach oben erstellt werden kann
     */
    public void setFaderCreateEnabled(boolean enabled) {
        this.faderCreateEnabled = enabled;
        faderRow.setOpacity(enabled ? 1.0 : 0.42);
        if (enabled) {
            Tooltip.uninstall(faderRow, faderDisabledTooltip);
        } else {
            Tooltip.install(faderRow, faderDisabledTooltip);
        }
    }

    /**
     * Setzt den Callback für "Fader erstellen" / "Zu Fader umwandeln".
     *
     * @param callback der Callback
     */
    public void setOnCreateFaderRequested(Runnable callback) {
        this.onCreateFaderRequested = callback;
    }

    /**
     * Setzt den Callback für "Encoder erstellen".
     *
     * @param callback der Callback
     */
    public void setOnCreateEncoderRequested(Runnable callback) {
        this.onCreateEncoderRequested = callback;
    }

    /**
     * Aktiviert oder deaktiviert den Eintrag „S2L hinzufügen“ (maximal 1 Sound2Light-Engine pro Matrix).
     *
     * @param enabled {@code true}, wenn noch keine Sound2Light-Engine vorhanden ist
     */
    public void setSound2LightCreateEnabled(boolean enabled) {
        this.sound2LightCreateEnabled = enabled;
        sound2LightRow.setOpacity(enabled ? 1.0 : 0.42);
        sound2LightRow.setDisable(!enabled);
    }

    /**
     * Setzt den Callback für „Sound2Light Engine hinzufügen“ im Kontextmenü.
     *
     * @param callback auszuführende Aktion bei Klick auf „Sound2Light Engine hinzufügen“
     */
    public void setOnAddSound2LightRequested(Runnable callback) {
        this.onAddSound2LightRequested = callback;
    }

    /**
     * Setzt den Callback, der beim Klick auf "Löschen" ausgeführt wird.
     *
     * @param callback der Callback
     */
    public void setOnDeleteRequested(Runnable callback) {
        this.onDeleteRequested = callback;
    }

    /**
     * Gibt das Untermenü-Popup zurück (für Tests).
     *
     * @return das {@link Popup}
     */
    public Popup getSubPopup() {
        return subPopup;
    }
}
