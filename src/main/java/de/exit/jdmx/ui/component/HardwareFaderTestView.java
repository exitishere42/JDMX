package de.exit.jdmx.ui.component;

import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Kompakte JavaFX-Test-View zum direkten visuellen Vergleich:
 * {@code HardwareFader (Hardware)} | {@code HardwareFader (Daslight)} | {@code HardwareEncoder (Daslight)}.
 */
public class HardwareFaderTestView extends Application {

    private final VBox root = new VBox(16);
    private final HardwareFader hardwareFader = new HardwareFader();
    private final HardwareFader daslightFader = new HardwareFader();
    private final HardwareEncoder daslightEncoder = new HardwareEncoder();

    private final Label hardwareValueLabel = new Label("0");
    private final Label daslightValueLabel = new Label("0");
    private final Label encoderValueLabel = new Label("0");

    /**
     * Erstellt die Vergleichs-Test-View mit Hardware-Fader, Daslight-Fader und Daslight-Drehencoder.
     */
    public HardwareFaderTestView() {
        root.setAlignment(Pos.CENTER);
        root.setPadding(new Insets(20));
        root.setStyle("-fx-background-color: #141414;");

        daslightFader.setFaderStyle(HardwareFader.FaderStyle.DASLIGHT);
        hardwareFader.setPrefSize(60, 220);
        daslightFader.setPrefSize(56, 220);
        daslightEncoder.setPrefSize(104, 104);

        hardwareFader.valueProperty().addListener((obs, oldVal, newVal) ->
                hardwareValueLabel.setText(String.valueOf(newVal.intValue())));
        daslightFader.valueProperty().addListener((obs, oldVal, newVal) ->
                daslightValueLabel.setText(String.valueOf(newVal.intValue())));
        daslightEncoder.valueProperty().addListener((obs, oldVal, newVal) ->
                encoderValueLabel.setText(String.valueOf(newVal.intValue())));

        VBox leftCard = createControlCard("Hardware", hardwareFader, hardwareValueLabel);
        VBox midCard = createControlCard("Daslight Fader", daslightFader, daslightValueLabel);
        VBox rightCard = createControlCard("Daslight Encoder", daslightEncoder, encoderValueLabel);

        HBox controlsRow = new HBox(14, leftCard, midCard, rightCard);
        controlsRow.setAlignment(Pos.CENTER);

        Button btn0 = createPresetButton("0", 0);
        Button btn128 = createPresetButton("128", 128);
        Button btn255 = createPresetButton("255", 255);
        HBox presetRow = new HBox(8, btn0, btn128, btn255);
        presetRow.setAlignment(Pos.CENTER);

        root.getChildren().addAll(controlsRow, presetRow);
    }

    private VBox createControlCard(String title, Node control, Label valueLabel) {
        Label titleLabel = new Label(title);
        titleLabel.setStyle("-fx-text-fill: #9CA3AF; -fx-font-size: 11px; -fx-font-weight: bold;");

        valueLabel.setStyle("-fx-text-fill: #38BDF8; -fx-font-size: 13px; -fx-font-weight: bold;");

        VBox cardContent = new VBox(10, titleLabel, control, valueLabel);
        cardContent.setAlignment(Pos.CENTER);
        cardContent.setMinSize(116, 285);
        cardContent.setPrefSize(116, 285);
        cardContent.setPadding(new Insets(10));
        cardContent.setStyle("-fx-background-color: #1A1A1C; -fx-border-color: #38383E; -fx-border-width: 1px; -fx-border-radius: 4px; -fx-background-radius: 4px;");
        return cardContent;
    }

    private Button createPresetButton(String label, int targetValue) {
        Button btn = new Button(label);
        btn.getStyleClass().add("tempo-bottom-btn");
        btn.setOnAction(e -> {
            hardwareFader.setValue(targetValue);
            daslightFader.setValue(targetValue);
            daslightEncoder.setValue(targetValue);
        });
        return btn;
    }

    /**
     * Liefert den Wurzel-Container dieser Test-View.
     *
     * @return Root-VBox
     */
    public VBox getRoot() {
        return root;
    }

    /**
     * Liefert den Hardware-Stil-Fader.
     *
     * @return Hardware-Fader
     */
    public HardwareFader getFader() {
        return hardwareFader;
    }

    /**
     * Liefert den Daslight-Stil-Fader.
     *
     * @return Daslight-Fader
     */
    public HardwareFader getDaslightFader() {
        return daslightFader;
    }

    /**
     * Liefert den Daslight-Stil-Drehencoder.
     *
     * @return Daslight-Encoder
     */
    public HardwareEncoder getDaslightEncoder() {
        return daslightEncoder;
    }

    @Override
    public void start(Stage primaryStage) {
        Scene scene = new Scene(root, 430, 390);
        var cssUrl = getClass().getResource("/de/exit/jdmx/styles/studio-dark.css");
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        }
        primaryStage.setTitle("Daslight Fader & Encoder Test-View");
        primaryStage.setScene(scene);
        primaryStage.show();
    }

    /**
     * Startpunkt zum direkten Öffnen der isolierten Fader- & Encoder-Test-View.
     *
     * @param args Kommandozeilenargumente
     */
    public static void main(String[] args) {
        launch(args);
    }

    /**
     * Separater Starter ohne {@link Application}-Vererbung für unmodularen Classpath-Start.
     */
    public static final class Launcher {
        private Launcher() {}

        /**
         * Startet {@link HardwareFaderTestView} über {@link Application#launch}.
         *
         * @param args Kommandozeilenargumente
         */
        public static void main(String[] args) {
            Application.launch(HardwareFaderTestView.class, args);
        }
    }
}
