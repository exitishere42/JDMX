package de.exit.jdmx.ui.desk;

import de.exit.jdmx.core.i18n.I18n;
import de.exit.jdmx.core.model.ChannelDefinition;
import de.exit.jdmx.core.model.ExplorerItem;
import de.exit.jdmx.core.model.FixtureInstance;
import de.exit.jdmx.service.DmxService;
import de.exit.jdmx.service.ProjectExplorerService;
import de.exit.jdmx.service.SettingsService;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Arbeitsbereich für Tab 2 (LightDesk - Fader-Pult & Live-Steuerung).
 * <p>
 * Bietet ein professionelles Lichtmischpult-Layout mit Faderdock und schlanker Fixture-Leiste:
 * <ul>
 *     <li><b>Kopfzeile:</b> Universums-Umschaltung (Universum 1–4) mit autom. DMX-Puffer-Synchronisation.</li>
 *     <li><b>Oberes Fader-Dock:</b> Puristische Canvas-Balken mit DMX-Pegelwert (0..255), Kanalnummer,
 *         Funktions-Icons von lucide.dev, Custom-Scrollbar und Doppel-/Rechtsklick-Schnellnullung.</li>
 *     <li><b>Unterer Bereich:</b> Schlanke {@link DeskFixtureBarView} mit einzeiliger Darstellung aller
 *         gepatchten Geräte (Brand Model │ Start–End │ N Kanäle) und Klick-zu-Kanal-Navigation.</li>
 * </ul>
 * </p>
 */
public class LightDeskWorkspaceView extends VBox {

    public static final int TOTAL_CHANNELS = CanvasDeskView.TOTAL_CHANNELS;

    private final DmxService dmxService;
    private final ProjectExplorerService explorerService;

    // Header Controls
    private final ComboBox<String> comboUniverse;
    private Label lblUniverse;
    private ToggleButton btnHardwareFaderTest;

    // Layout
    private final SplitPane splitPane;
    private final VBox topFaderDock;
    private final StackPane bottomWorkspaceArea;
    private final CanvasDeskView canvasDeskView;
    private final DeskFixtureBarView deskFixtureBarView;

    private final DmxService.ChannelChangeListener dmxChannelListener;
    private boolean updatingFromDmx = false;

    /**
     * Erstellt einen neuen LightDesk-Arbeitsbereich mit voller DMX- und Projekt-Synchronisation.
     *
     * @param dmxService      DMX-Service für reale Universumsdaten & Netzwerk-Output
     * @param explorerService Projekt-Explorer-Service für gepatchte Scheinwerfer
     */
    public LightDeskWorkspaceView(DmxService dmxService, ProjectExplorerService explorerService) {
        this(dmxService, explorerService, null);
    }

    /**
     * Erstellt einen neuen LightDesk-Arbeitsbereich mit voller DMX-, Projekt- und Einstellungs-Synchronisation.
     *
     * @param dmxService      DMX-Service für reale Universumsdaten &amp; Netzwerk-Output
     * @param explorerService Projekt-Explorer-Service für gepatchte Scheinwerfer
     * @param settingsService Einstellungs-Service für das Fader-Design (optional)
     */
    public LightDeskWorkspaceView(DmxService dmxService, ProjectExplorerService explorerService, SettingsService settingsService) {
        this.dmxService = Objects.requireNonNull(dmxService, "dmxService darf nicht null sein");
        this.explorerService = explorerService;

        getStyleClass().add("lightdesk-workspace");
        setSpacing(0);
        VBox.setVgrow(this, Priority.ALWAYS);

        // 1. Headerzeile initialisieren
        this.comboUniverse = new ComboBox<>();
        HBox headerBar = buildHeaderBar();

        // 2. Oberes Fader-Dock (CanvasDeskView)
        this.canvasDeskView = new CanvasDeskView();
        if (settingsService != null) {
            canvasDeskView.setFaderDesign(settingsService.getFaderDesign());
            settingsService.addFaderDesignListener(design -> Platform.runLater(() -> canvasDeskView.setFaderDesign(design)));
        }

        this.topFaderDock = new VBox(canvasDeskView);
        topFaderDock.getStyleClass().add("desk-top-dock");
        VBox.setVgrow(canvasDeskView, Priority.ALWAYS);

        // 3. Unterer Bereich: Schlanke DeskFixtureBarView
        this.deskFixtureBarView = new DeskFixtureBarView();
        this.bottomWorkspaceArea = new StackPane(deskFixtureBarView);
        bottomWorkspaceArea.getStyleClass().add("desk-bottom-workspace");

        // 4. Vertikaler SplitPane (Feste 50/50-Aufteilung, nicht verschiebbar)
        this.splitPane = new SplitPane();
        splitPane.setOrientation(Orientation.VERTICAL);
        splitPane.getStyleClass().add("desk-vertical-split");
        splitPane.getItems().addAll(topFaderDock, bottomWorkspaceArea);
        splitPane.setDividerPositions(0.5);
        splitPane.getDividers().get(0).positionProperty().addListener((obs, oldPos, newPos) -> {
            if (Math.abs(newPos.doubleValue() - 0.5) > 0.001) {
                splitPane.setDividerPositions(0.5);
            }
        });
        splitPane.skinProperty().addListener((obs, oldSkin, newSkin) -> {
            if (newSkin != null) {
                Platform.runLater(() -> splitPane.lookupAll(".split-pane-divider")
                        .forEach(div -> div.setMouseTransparent(true)));
            }
        });
        SplitPane.setResizableWithParent(topFaderDock, true);
        SplitPane.setResizableWithParent(bottomWorkspaceArea, true);
        VBox.setVgrow(splitPane, Priority.ALWAYS);

        getChildren().addAll(headerBar, splitPane);

        // ==========================================
        // 5. Bidirektionale DMX- & UI-Logik verdrahten
        // ==========================================

        // A. Fader-Änderung im Canvas -> DMX-Ausgabe über DmxService (nur wenn durch Benutzer ausgelöst)
        this.canvasDeskView.setOnChannelValueChanged((channel, value) -> {
            if (updatingFromDmx) {
                return;
            }
            int uniIdx = getSelectedUniverseIndex();
            dmxService.setChannel(uniIdx, channel, value);
        });

        // B. Externe DMX-Änderungen (z. B. durch Stage, Chaser, Blackout) -> Fader im Desk synchronisieren
        this.dmxChannelListener = (uniIdx, channel, value) -> {
            if (uniIdx == getSelectedUniverseIndex()) {
                Platform.runLater(() -> {
                    if (canvasDeskView.getChannelValue(channel) != value) {
                        updatingFromDmx = true;
                        try {
                            canvasDeskView.setChannelValue(channel, value);
                        } finally {
                            updatingFromDmx = false;
                        }
                    }
                });
            }
        };
        this.dmxService.addChannelChangeListener(dmxChannelListener);

        // C. Klick auf Fixture in der Leiste -> Faderdock sofort zentriert zum Startkanal scrollen
        this.deskFixtureBarView.setOnJumpToChannel(this::scrollToChannel);

        // Gepatchte Geräte laden & Event-Listener verdrahten
        refreshPatchedFixtures();
        loadUniverseValues(getSelectedUniverseIndex());

        if (explorerService != null) {
            explorerService.addChangeListener(() -> Platform.runLater(this::refreshPatchedFixtures));
        }

        // Dynamischer Sprachwechsel
        I18n.addLanguageChangeListener(lang -> {
            if (Platform.isFxApplicationThread()) {
                updateLocalization();
            } else {
                Platform.runLater(this::updateLocalization);
            }
        });
    }

    private HBox buildHeaderBar() {
        HBox header = new HBox(12);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(8, 14, 8, 14));
        header.getStyleClass().add("desk-header-bar");

        // Universums-Dropdown
        comboUniverse.getItems().addAll(
                I18n.get("fixture.universe_n", 1),
                I18n.get("fixture.universe_n", 2),
                I18n.get("fixture.universe_n", 3),
                I18n.get("fixture.universe_n", 4)
        );
        comboUniverse.setValue(I18n.get("fixture.universe_n", 1));
        comboUniverse.getStyleClass().add("desk-universe-combo");
        comboUniverse.valueProperty().addListener((obs, oldVal, newVal) -> {
            refreshPatchedFixtures();
            loadUniverseValues(getSelectedUniverseIndex());
        });

        this.lblUniverse = new Label(I18n.get("io.col.universe") + ":");

        // Umschalter zwischen Standard-Balken und Hardware-/Modern-Fadern
        this.btnHardwareFaderTest = new ToggleButton("Hardware-Fader");
        btnHardwareFaderTest.getStyleClass().add("toolbar-toggle-button");
        btnHardwareFaderTest.setOnAction(e -> canvasDeskView.setHardwareFaderMode(btnHardwareFaderTest.isSelected()));

        header.getChildren().addAll(lblUniverse, comboUniverse, btnHardwareFaderTest);
        return header;
    }

    /**
     * Scrollt die Faderbank horizontal so, dass der Zielkanal sichtbar und zentriert wird.
     *
     * @param channel 1-basierter Kanal (1 bis 512)
     */
    public void scrollToChannel(int channel) {
        canvasDeskView.scrollToChannel(channel);
    }

    /**
     * Setzt alle 512 Kanäle des aktuellen Universums in der UI und im DMX-Backend auf 0 zurück.
     */
    public void resetAllChannels() {
        int uniIdx = getSelectedUniverseIndex();
        for (int ch = 1; ch <= TOTAL_CHANNELS; ch++) {
            dmxService.setChannel(uniIdx, ch, 0);
        }
        canvasDeskView.resetAll();
    }

    /**
     * Lädt die aktuellen DMX-Pufferwerte aus dem Service in das Fader-Desk.
     *
     * @param universeIndex Null-basierter Universums-Index (0 bis 3)
     */
    public void loadUniverseValues(int universeIndex) {
        if (dmxService == null || universeIndex < 0 || universeIndex >= dmxService.getUniverseCount()) {
            return;
        }
        byte[] data = dmxService.getUniverse(universeIndex).getDmxData();
        for (int i = 0; i < TOTAL_CHANNELS; i++) {
            int val = data[i] & 0xFF;
            canvasDeskView.setChannelValue(i + 1, val);
        }
    }

    /**
     * Führt eine standardkonforme Locate-Funktion für das gewählte Fixture aus.
     * (Dimmer 100%, Pan/Tilt Mitte, Shutter offen, RGBW 100%).
     *
     * @param fixture Scheinwerfer-Instanz
     */
    public void locateFixture(FixtureInstance fixture) {
        if (fixture == null || fixture.getActiveMode() == null) {
            return;
        }
        int uniIdx = fixture.getUniverse() - 1;
        int start = fixture.getStartAddress();

        for (ChannelDefinition ch : fixture.getActiveMode().getChannels()) {
            int absAddr = start + ch.index() - 1;
            boolean isStrobe = ch.name().toLowerCase(java.util.Locale.ROOT).contains("strobe")
                    || ch.name().toLowerCase(java.util.Locale.ROOT).contains("strobo");
            int val = switch (ch.type()) {
                case DIMMER -> 255;
                case SHUTTER -> isStrobe ? 0 : 255;
                case PAN, TILT -> 128;
                case RED, GREEN, BLUE, WHITE, AMBER, UV -> 255;
                default -> 0;
            };
            dmxService.setChannel(uniIdx, absAddr, val);
        }
    }

    /**
     * Setzt die Intensität des Scheinwerfers auf 100 % (Full).
     *
     * @param fixture Scheinwerfer-Instanz
     */
    public void fullFixture(FixtureInstance fixture) {
        if (fixture == null) return;
        dmxService.setIntensity(fixture, 1.0);
    }

    /**
     * Setzt die Intensität des Scheinwerfers auf 0 % (Zero / Aus).
     *
     * @param fixture Scheinwerfer-Instanz
     */
    public void zeroFixture(FixtureInstance fixture) {
        if (fixture == null) return;
        dmxService.setIntensity(fixture, 0.0);
    }

    /**
     * Aktualisiert die gepatchten Scheinwerfer und beschriftet die zugehörigen Kanalstreifen.
     */
    public void refreshPatchedFixtures() {
        canvasDeskView.clearFixtureAssignments();

        if (explorerService == null) {
            deskFixtureBarView.setFixtures(List.of(), getSelectedUniverseIndex() + 1);
            return;
        }

        // Snapshot-Kopie verhindert ConcurrentModificationException bei parallelen Updates
        List<ExplorerItem> devices = new ArrayList<>(explorerService.getItemsInFolder(ProjectExplorerService.FOLDER_DEVICES_ID));
        int selectedUniverse = getSelectedUniverseIndex(); // 0-basiert (0 bis 3)

        deskFixtureBarView.setFixtures(devices, selectedUniverse + 1);

        for (ExplorerItem item : devices) {
            FixtureInstance instance = item.getFixtureInstance();
            if (instance == null) {
                continue;
            }

            // Nur Scheinwerfer des aktuell gewählten Universums zuordnen
            if (instance.getUniverse() == selectedUniverse + 1) {
                int startAddr = instance.getStartAddress();
                if (instance.getActiveMode() != null && instance.getActiveMode().getChannels() != null) {
                    List<ChannelDefinition> channels = instance.getActiveMode().getChannels();
                    for (int i = 0; i < channels.size(); i++) {
                        int ch = startAddr + i;
                        if (ch >= 1 && ch <= TOTAL_CHANNELS) {
                            ChannelDefinition chDef = channels.get(i);
                            canvasDeskView.assignFixtureChannel(ch, instance.getName(), chDef.type(), item.getColor(), i + 1, chDef.name());
                        }
                    }
                }
            }
        }
    }

    private int getSelectedUniverseIndex() {
        int idx = comboUniverse.getSelectionModel().getSelectedIndex();
        if (idx >= 0 && idx < 4) {
            return idx;
        }
        String val = comboUniverse.getValue();
        if (val == null) return 0;
        for (int i = 1; i <= 4; i++) {
            if (val.contains(String.valueOf(i))) {
                return i - 1;
            }
        }
        return 0;
    }

    /**
     * Aktualisiert alle lokalisierten Texte bei einem Sprachwechsel.
     */
    public void updateLocalization() {
        if (lblUniverse != null) {
            lblUniverse.setText(I18n.get("io.col.universe") + ":");
        }
        int curIdx = getSelectedUniverseIndex();
        comboUniverse.getItems().setAll(
                I18n.get("fixture.universe_n", 1),
                I18n.get("fixture.universe_n", 2),
                I18n.get("fixture.universe_n", 3),
                I18n.get("fixture.universe_n", 4)
        );
        comboUniverse.getSelectionModel().select(Math.max(0, Math.min(3, curIdx)));
    }

    public ComboBox<String> getUniverseComboBox() {
        return comboUniverse;
    }

    public CanvasDeskView getCanvasDeskView() {
        return canvasDeskView;
    }

    public DeskFixtureBarView getDeskFixtureBarView() {
        return deskFixtureBarView;
    }

    public SplitPane getSplitPane() {
        return splitPane;
    }

    public VBox getTopFaderDock() {
        return topFaderDock;
    }

    public StackPane getBottomWorkspaceArea() {
        return bottomWorkspaceArea;
    }

    public ToggleButton getHardwareFaderToggle() {
        return btnHardwareFaderTest;
    }
}
