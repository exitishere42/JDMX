package de.exit.jdmx.ui.matrix;

import de.exit.jdmx.ui.icon.LucideIcon;
import javafx.animation.PauseTransition;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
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

    private final VBox mainContainer;
    private final HBox midiRow;
    private final Popup subPopup = new Popup();
    private final VBox subContainer;
    private final HBox midiLearnRow;
    private final StackPane learnIconHolder;
    private final Label learnLabel;

    private Runnable onMidiLearnRequested;
    private Runnable onLearnCancelled;
    private Runnable onDeleteRequested;
    private boolean isLearning = false;
    private Window ownerWindow;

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

        Region divider = new Region();
        divider.setPrefHeight(1);
        divider.setMinHeight(1);
        divider.setMaxHeight(1);
        divider.setStyle("-fx-background-color: #2E2E2E;");

        HBox deleteRow = new HBox(10);
        deleteRow.getStyleClass().add("timeline-context-item");
        deleteRow.setAlignment(Pos.CENTER_LEFT);
        deleteRow.setPadding(new Insets(7, 10, 7, 10));
        LucideIcon deleteIcon = new LucideIcon("trash-2", 14, Color.web("#EF4444"));
        Label deleteText = new Label("Löschen");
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

        mainContainer.getChildren().addAll(midiRow, divider, deleteRow);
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
        learnIconHolder.getChildren().setAll(new LucideIcon("circle", 13, Color.web("#9CA3AF")));

        this.learnLabel = new Label("MIDI Learn");
        learnLabel.getStyleClass().add("timeline-context-label");

        midiLearnRow.getChildren().addAll(learnIconHolder, learnLabel);
        subContainer.getChildren().add(midiLearnRow);
        subPopup.getContent().add(subContainer);

        // Hover auf MIDI öffnet das zweite Dropdown rechts daneben
        midiRow.setOnMouseEntered(e -> showSubMenu());

        // Klick auf MIDI Learn startet Record-Modus und hält beide Menüs offen
        midiLearnRow.setOnMouseClicked(e -> {
            if (!isLearning) {
                startLearnState();
                if (onMidiLearnRequested != null) {
                    onMidiLearnRequested.run();
                }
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
        learnIconHolder.getChildren().setAll(new LucideIcon("circle", 13, Color.web("#9CA3AF")));
        learnLabel.setText("MIDI Learn");
    }

    private void startLearnState() {
        isLearning = true;
        setAutoHide(false);
        learnIconHolder.getChildren().setAll(new LucideIcon("circle", 13, Color.web("#EF4444")));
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
     * Setzt den Callback, der beim Abbrechen von MIDI Learn ausgeführt wird.
     *
     * @param callback der Callback
     */
    public void setOnLearnCancelled(Runnable callback) {
        this.onLearnCancelled = callback;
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
