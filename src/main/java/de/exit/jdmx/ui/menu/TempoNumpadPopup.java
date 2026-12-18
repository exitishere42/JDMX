package de.exit.jdmx.ui.menu;

import de.exit.jdmx.service.TempoService;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Rechtsklick-Popup für den Tap-Tempo-Button in der {@link de.exit.jdmx.ui.HeaderBar}.
 * <p>
 * Bietet ein Numpad zur direkten manuellen Eingabe eines BPM-Werts ({@value TempoService#MIN_BPM}–{@value TempoService#MAX_BPM})
 * sowie unten 3 gleich große Zusatz-Buttons ({@code T1}, {@code T2} als Platzhalter sowie {@code Live} zum
 * Umschalten des grünen Takt-Blinkens).
 * </p>
 */
public class TempoNumpadPopup extends Popup {

    private final VBox root;
    private final Label displayLabel;
    private final Button tempButton1;
    private final Button tempButton2;
    private final ToggleButton liveToggleButton;

    private final StringBuilder inputBuffer = new StringBuilder();
    private int fallbackBpm = TempoService.DEFAULT_BPM;

    private IntConsumer onBpmConfirmed;
    private Consumer<Boolean> onLiveToggled;

    /**
     * Erstellt ein neues {@link TempoNumpadPopup} im Studio-Dark-Design.
     */
    public TempoNumpadPopup() {
        setAutoHide(true);
        setHideOnEscape(true);

        root = new VBox(8);
        root.getStyleClass().addAll("action-menu-popup", "tempo-numpad-popup");
        root.setMinWidth(210);
        root.setPrefWidth(210);

        displayLabel = new Label(TempoService.DEFAULT_BPM + " BPM");
        displayLabel.getStyleClass().add("tempo-numpad-display");
        displayLabel.setMaxWidth(Double.MAX_VALUE);
        displayLabel.setAlignment(Pos.CENTER_RIGHT);

        GridPane numpadGrid = createNumpadGrid();

        Separator separator = new Separator();
        separator.getStyleClass().add("menu-separator");

        tempButton1 = createBottomButton("T1");
        tempButton2 = createBottomButton("T2");
        liveToggleButton = new ToggleButton("Live");
        liveToggleButton.setSelected(false);
        liveToggleButton.getStyleClass().addAll("tempo-bottom-btn", "tempo-live-btn");
        liveToggleButton.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(liveToggleButton, Priority.ALWAYS);
        liveToggleButton.setOnAction(e -> {
            if (onLiveToggled != null) {
                onLiveToggled.accept(liveToggleButton.isSelected());
            }
        });

        HBox bottomRow = new HBox(6, tempButton1, tempButton2, liveToggleButton);
        bottomRow.setAlignment(Pos.CENTER);

        root.getChildren().addAll(displayLabel, numpadGrid, separator, bottomRow);

        // Tastatur-Unterstützung für schnelle Eingabe bei geöffnetem Popup
        root.setOnKeyPressed(e -> {
            KeyCode code = e.getCode();
            if (code.isDigitKey() || code.isKeypadKey()) {
                String txt = e.getText();
                if (txt != null && txt.length() == 1 && Character.isDigit(txt.charAt(0))) {
                    pressDigit(txt.charAt(0) - '0');
                    e.consume();
                }
            } else if (code == KeyCode.BACK_SPACE) {
                backspace();
                e.consume();
            } else if (code == KeyCode.ENTER) {
                confirmInput();
                e.consume();
            }
        });

        getContent().add(root);
    }

    private GridPane createNumpadGrid() {
        GridPane grid = new GridPane();
        grid.setHgap(6);
        grid.setVgap(6);

        for (int c = 0; c < 3; c++) {
            ColumnConstraints col = new ColumnConstraints();
            col.setPercentWidth(33.333);
            grid.getColumnConstraints().add(col);
        }

        int[][] digits = {
                {7, 8, 9},
                {4, 5, 6},
                {1, 2, 3}
        };
        for (int row = 0; row < digits.length; row++) {
            for (int col = 0; col < 3; col++) {
                int digit = digits[row][col];
                Button btn = createKeyButton(String.valueOf(digit), "tempo-numpad-key");
                btn.setOnAction(e -> pressDigit(digit));
                grid.add(btn, col, row);
            }
        }

        Button clearBtn = createKeyButton("C", "tempo-numpad-key", "tempo-numpad-clear");
        clearBtn.setOnAction(e -> clearInput());
        grid.add(clearBtn, 0, 3);

        Button zeroBtn = createKeyButton("0", "tempo-numpad-key");
        zeroBtn.setOnAction(e -> pressDigit(0));
        grid.add(zeroBtn, 1, 3);

        Button okBtn = createKeyButton("OK", "tempo-numpad-key", "tempo-numpad-ok");
        okBtn.setOnAction(e -> confirmInput());
        grid.add(okBtn, 2, 3);

        return grid;
    }

    private Button createKeyButton(String label, String... styleClasses) {
        Button btn = new Button(label);
        btn.getStyleClass().addAll(styleClasses);
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setFocusTraversable(false);
        return btn;
    }

    private Button createBottomButton(String label) {
        Button btn = new Button(label);
        btn.getStyleClass().add("tempo-bottom-btn");
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setFocusTraversable(false);
        HBox.setHgrow(btn, Priority.ALWAYS);
        return btn;
    }

    /**
     * Bereitet das Popup vor dem Anzeigen mit dem aktuellen BPM-Wert und Live-Status vor.
     *
     * @param currentBpm    Aktuell gesetzter BPM-Wert
     * @param liveBeatPulse Aktueller Status des Live-Beat-Blinkens
     */
    public void prepareForShow(int currentBpm, boolean liveBeatPulse) {
        this.fallbackBpm = clampBpm(currentBpm);
        this.inputBuffer.setLength(0);
        this.liveToggleButton.setSelected(liveBeatPulse);
        updateDisplay();
    }

    /**
     * Fügt der aktuellen BPM-Eingabe eine Ziffer (0–9, max. 3 Stellen) hinzu.
     *
     * @param digit Ziffer 0..9
     */
    public void pressDigit(int digit) {
        if (digit < 0 || digit > 9 || inputBuffer.length() >= 3) {
            return;
        }
        if (inputBuffer.isEmpty() && digit == 0) {
            return;
        }
        inputBuffer.append(digit);
        updateDisplay();
    }

    /**
     * Löscht die letzte eingegebene Ziffer.
     */
    public void backspace() {
        if (!inputBuffer.isEmpty()) {
            inputBuffer.deleteCharAt(inputBuffer.length() - 1);
            updateDisplay();
        }
    }

    /**
     * Setzt die manuelle Eingabe zurück und zeigt wieder den aktuellen BPM-Wert an.
     */
    public void clearInput() {
        inputBuffer.setLength(0);
        updateDisplay();
    }

    /**
     * Übernimmt den eingegebenen BPM-Wert (begrenzt auf {@value TempoService#MIN_BPM}..{@value TempoService#MAX_BPM}),
     * benachrichtigt den Callback und schließt das Popup.
     */
    public void confirmInput() {
        int resultBpm = fallbackBpm;
        if (!inputBuffer.isEmpty()) {
            try {
                resultBpm = clampBpm(Integer.parseInt(inputBuffer.toString()));
            } catch (NumberFormatException ignored) {
                resultBpm = fallbackBpm;
            }
        }
        if (onBpmConfirmed != null) {
            onBpmConfirmed.accept(resultBpm);
        }
        if (isShowing()) {
            hide();
        }
    }

    private void updateDisplay() {
        String text = inputBuffer.isEmpty()
                ? fallbackBpm + " BPM"
                : inputBuffer + " BPM";
        displayLabel.setText(text);
    }

    private static int clampBpm(int bpm) {
        return Math.max(TempoService.MIN_BPM, Math.min(TempoService.MAX_BPM, bpm));
    }

    /**
     * Skaliert das Popup proportional zum aktiven UI-Skalierungsfaktor.
     *
     * @param scale Skalierungsfaktor
     */
    public void setScale(double scale) {
        double safeScale = Math.max(0.5, Math.min(2.5, scale));
        root.setScaleX(safeScale);
        root.setScaleY(safeScale);
    }

    /**
     * Liefert den aktuell im Display angezeigten Text.
     *
     * @return Anzeigetext (z. B. {@code "120 BPM"})
     */
    public String getDisplayText() {
        return displayLabel.getText();
    }

    /**
     * Registriert den Callback für bestätigte BPM-Werte.
     *
     * @param handler Callback mit neuem BPM-Wert
     */
    public void setOnBpmConfirmed(IntConsumer handler) {
        this.onBpmConfirmed = handler;
    }

    /**
     * Registriert den Callback für das Umschalten des Live-Buttons.
     *
     * @param handler Callback mit neuem Live-Status
     */
    public void setOnLiveToggled(Consumer<Boolean> handler) {
        this.onLiveToggled = handler;
    }

    /**
     * Liefert den ersten unteren Platzhalter-Button ({@code T1}).
     *
     * @return Button {@code T1}
     */
    public Button getTempButton1() {
        return tempButton1;
    }

    /**
     * Liefert den zweiten unteren Platzhalter-Button ({@code T2}).
     *
     * @return Button {@code T2}
     */
    public Button getTempButton2() {
        return tempButton2;
    }

    /**
     * Liefert den unteren {@code Live}-ToggleButton.
     *
     * @return ToggleButton {@code Live}
     */
    public ToggleButton getLiveToggleButton() {
        return liveToggleButton;
    }
}
