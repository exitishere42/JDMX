package de.exit.jdmx.ui.matrix;

import de.exit.jdmx.core.model.ExplorerItem;
import de.exit.jdmx.core.model.ExplorerItemType;
import de.exit.jdmx.service.ChaserService;
import de.exit.jdmx.service.DmxService;
import de.exit.jdmx.service.MatrixService;
import de.exit.jdmx.service.ProjectExplorerService;
import de.exit.jdmx.service.SceneService;
import javafx.application.Platform;
import javafx.geometry.Orientation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-Tests für den {@link MatrixWorkspaceView} (Tab 3: Button Matrix).
 * Verifiziert das StageView-äquivalente SplitPane-Layout mit dem Project Explorer auf der rechten Seite
 * und dem Button-Grid sowie dem Steuerungsdock auf der linken Seite.
 */
class MatrixWorkspaceViewTest {

    @BeforeAll
    static void initJavaFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // JavaFX Toolkit bereits initialisiert
        }
    }

    @Test
    @DisplayName("MatrixWorkspaceView baut ein horizontales SplitPane mit Grid links und Explorer rechts auf")
    void testLayoutStructure() {
        DmxService dmxService = Mockito.mock(DmxService.class);
        SceneService sceneService = Mockito.mock(SceneService.class);
        ChaserService chaserService = Mockito.mock(ChaserService.class);
        ProjectExplorerService explorerService = new ProjectExplorerService();
        MatrixService matrixService = new MatrixService(dmxService, sceneService, chaserService);

        MatrixWorkspaceView workspace = new MatrixWorkspaceView(matrixService, explorerService);

        assertThat(workspace.getOrientation()).isEqualTo(Orientation.HORIZONTAL);
        assertThat(workspace.getItems()).hasSize(2);
        assertThat(workspace.getMainArea()).isNotNull();
        assertThat(workspace.getProjectExplorerView()).isNotNull();

        assertThat(workspace.getItems().get(1)).isEqualTo(workspace.getProjectExplorerView());
    }

    @Test
    @DisplayName("MatrixWorkspaceView unterstützt das Ein- und Ausklappen des Project Explorers")
    void testCollapseExpandExplorer() {
        DmxService dmxService = Mockito.mock(DmxService.class);
        SceneService sceneService = Mockito.mock(SceneService.class);
        ChaserService chaserService = Mockito.mock(ChaserService.class);
        ProjectExplorerService explorerService = new ProjectExplorerService();
        MatrixService matrixService = new MatrixService(dmxService, sceneService, chaserService);

        MatrixWorkspaceView workspace = new MatrixWorkspaceView(matrixService, explorerService);

        assertThat(workspace.isExplorerCollapsed()).isFalse();
        workspace.toggleProjectExplorer();
        assertThat(workspace.isExplorerCollapsed()).isTrue();
        assertThat(workspace.getProjectExplorerView().isVisible()).isFalse();
        assertThat(workspace.getProjectExplorerView().isManaged()).isFalse();
        workspace.toggleProjectExplorer();
        assertThat(workspace.isExplorerCollapsed()).isFalse();
        assertThat(workspace.getProjectExplorerView().isVisible()).isTrue();
        assertThat(workspace.getProjectExplorerView().isManaged()).isTrue();
    }

    @Test
    @DisplayName("MatrixWorkspaceView synchronisiert die Divider-Position mit Stage-Werten")
    void testDividerPositionSync() {
        DmxService dmxService = Mockito.mock(DmxService.class);
        SceneService sceneService = Mockito.mock(SceneService.class);
        ChaserService chaserService = Mockito.mock(ChaserService.class);
        ProjectExplorerService explorerService = new ProjectExplorerService();
        MatrixService matrixService = new MatrixService(dmxService, sceneService, chaserService);

        MatrixWorkspaceView workspace = new MatrixWorkspaceView(matrixService, explorerService);

        assertThat(workspace.getHorizontalDividerPosition()).isEqualTo(MatrixWorkspaceView.DEFAULT_HORIZONTAL_RATIO);
        workspace.setHorizontalDividerPosition(0.82);
        assertThat(workspace.getHorizontalDividerPosition()).isEqualTo(0.82);
    }

    @Test
    @DisplayName("MatrixWorkspaceView berechnet und rendert das vollflächige Outline-Raster dynamisch")
    void testDynamicOutlineGrid() {
        DmxService dmxService = Mockito.mock(DmxService.class);
        SceneService sceneService = Mockito.mock(SceneService.class);
        ChaserService chaserService = Mockito.mock(ChaserService.class);
        ProjectExplorerService explorerService = new ProjectExplorerService();
        MatrixService matrixService = new MatrixService(dmxService, sceneService, chaserService);

        MatrixWorkspaceView workspace = new MatrixWorkspaceView(matrixService, explorerService);

        assertThat(workspace.getSlotGrid()).isNotNull();
        assertThat(workspace.getMainArea().getMinWidth()).isEqualTo(0.0);
        assertThat(workspace.getSlotGrid().getMinWidth()).isEqualTo(0.0);
        assertThat(workspace.getMainArea().getClip()).isNotNull();
        // Berechnung für 500x300 px Fläche: (500 - 32 + 10) / 106 = 4 Spalten, (300 - 32 + 10) / 106 = 2 Zeilen
        workspace.updateSlotGridForSize(500.0, 300.0);
        assertThat(workspace.getSlotNodes()).hasSize(8);
        workspace.getSlotNodes().forEach(slot -> {
            assertThat(slot.getPrefWidth()).isEqualTo(MatrixWorkspaceView.BUTTON_SIZE);
            assertThat(slot.getPrefHeight()).isEqualTo(MatrixWorkspaceView.BUTTON_SIZE);
            assertThat(slot.isPickOnBounds()).isTrue();
            assertThat(slot.getStyleClass()).contains("matrix-slot-outline");
        });
    }

    @Test
    @DisplayName("Drop eines ExplorerItems erzeugt einen Flash-Button und Press/Release steuert den MatrixService")
    void testDropCreatesFlashButtonAndPressRelease() {
        DmxService dmxService = Mockito.mock(DmxService.class);
        SceneService sceneService = Mockito.mock(SceneService.class);
        ChaserService chaserService = Mockito.mock(ChaserService.class);
        ProjectExplorerService explorerService = new ProjectExplorerService();
        MatrixService matrixService = Mockito.spy(new MatrixService(dmxService, sceneService, chaserService));

        MatrixWorkspaceView workspace = new MatrixWorkspaceView(matrixService, explorerService);
        workspace.updateSlotGridForSize(500.0, 300.0);

        ExplorerItem sceneItem = new ExplorerItem("scene-1", "Strobe", ExplorerItemType.PRESET, false, "sun", javafx.scene.paint.Color.WHITE);
        explorerService.addItem(sceneItem);

        workspace.assignExplorerItemToSlot(0, 1, sceneItem);

        assertThat(workspace.getAssignedButtons()).hasSize(1);
        var btn = workspace.getAssignedButtons().getFirst();
        assertThat(btn.getText()).isEqualTo("Strobe");
        assertThat(btn.getStyleClass()).contains("matrix-pad-btn");
        assertThat(btn.getPrefWidth()).isEqualTo(MatrixWorkspaceView.BUTTON_SIZE);
        assertThat(btn.getPrefHeight()).isEqualTo(MatrixWorkspaceView.BUTTON_SIZE);

        int expectedIndex = 0 * 4 + 1;
        var def = matrixService.getGrid().getButtons().get(expectedIndex);
        assertThat(def).isNotNull();

        workspace.pressSlotButton(expectedIndex);
        Mockito.verify(matrixService).pressButton(expectedIndex);

        workspace.releaseSlotButton(expectedIndex);
        Mockito.verify(matrixService).releaseButton(expectedIndex);
    }

    @Test
    @DisplayName("Drop auf großen Rastern (Index >= 48, z. B. Row 5 Col 10) erzeugt ebenfalls einen Button")
    void testDropOnLargeGridIndex() {
        DmxService dmxService = Mockito.mock(DmxService.class);
        SceneService sceneService = Mockito.mock(SceneService.class);
        ChaserService chaserService = Mockito.mock(ChaserService.class);
        ProjectExplorerService explorerService = new ProjectExplorerService();
        MatrixService matrixService = new MatrixService(dmxService, sceneService, chaserService);

        MatrixWorkspaceView workspace = new MatrixWorkspaceView(matrixService, explorerService);
        // Großes Fenster: 14 Spalten x 7 Zeilen = 98 Slots
        workspace.updateSlotGridForSize(1520.0, 780.0);

        ExplorerItem cuelistItem = new ExplorerItem("scene-40f8c352", "Cameo Red", ExplorerItemType.CUELIST, false, "list", javafx.scene.paint.Color.RED);
        explorerService.addItem(cuelistItem);

        workspace.assignExplorerItemToSlot(5, 10, cuelistItem);

        assertThat(workspace.getAssignedButtons()).hasSize(1);
        assertThat(workspace.getAssignedButtons().getFirst().getText()).isEqualTo("Cameo Red");
        var assignedDef = matrixService.getGrid().getButtons().values().stream()
                .filter(b -> "scene-40f8c352".equals(b.targetId()))
                .findFirst();
        assertThat(assignedDef).isPresent();
        assertThat(assignedDef.get().targetType()).isEqualTo(de.exit.jdmx.core.model.MatrixTargetType.SCENE);
    }

    @Test
    @DisplayName("Löschen eines zugewiesenen Buttons entfernt ihn und stellt die leere Outline wieder her")
    void testClearSlotButtonRemovesButtonAndRestoresOutline() {
        DmxService dmxService = Mockito.mock(DmxService.class);
        SceneService sceneService = Mockito.mock(SceneService.class);
        ChaserService chaserService = Mockito.mock(ChaserService.class);
        ProjectExplorerService explorerService = new ProjectExplorerService();
        MatrixService matrixService = Mockito.spy(new MatrixService(dmxService, sceneService, chaserService));

        MatrixWorkspaceView workspace = new MatrixWorkspaceView(matrixService, explorerService);
        workspace.updateSlotGridForSize(500.0, 300.0);

        ExplorerItem sceneItem = new ExplorerItem("scene-1", "Strobe", ExplorerItemType.PRESET, false, "sun", javafx.scene.paint.Color.WHITE);
        explorerService.addItem(sceneItem);

        workspace.assignExplorerItemToSlot(0, 1, sceneItem);
        assertThat(workspace.getAssignedButtons()).hasSize(1);

        int expectedIndex = 0 * 4 + 1;
        workspace.clearSlotButton(expectedIndex);

        Mockito.verify(matrixService).clearButton(expectedIndex);
        assertThat(workspace.getAssignedButtons()).isEmpty();
        assertThat(workspace.getSlotNodes()).hasSize(8);
    }

    @Test
    @DisplayName("Fader erstellen belegt 2 vertikale Slots nach oben und zeigt DMX-Werte 0-255")
    void testCreateFaderExpandsUpwardsAndShowsDmxRange() {
        DmxService dmxService = Mockito.mock(DmxService.class);
        SceneService sceneService = Mockito.mock(SceneService.class);
        ChaserService chaserService = Mockito.mock(ChaserService.class);
        ProjectExplorerService explorerService = new ProjectExplorerService();
        MatrixService matrixService = new MatrixService(dmxService, sceneService, chaserService);

        MatrixWorkspaceView workspace = new MatrixWorkspaceView(matrixService, explorerService);
        workspace.updateSlotGridForSize(500.0, 300.0);

        // In Zeile 0 (oberste Reihe) darf kein Fader nach oben erstellt werden
        assertThat(workspace.canCreateFaderAt(0, 1)).isFalse();
        // In Zeile 1 ist darüber (Zeile 0) frei -> erlaubt
        assertThat(workspace.canCreateFaderAt(1, 1)).isTrue();

        workspace.createFaderAtSlot(1, 1, "Dimmer");
        assertThat(workspace.getFaderNodes()).hasSize(1);
        assertThat(workspace.getSlotNodes()).hasSize(6); // 8 Slots - 2 belegte = 6 leere Outlines

        // Löschen gibt beide Slots wieder frei
        workspace.clearFaderAtSlot(0, 1);
        assertThat(workspace.getFaderNodes()).isEmpty();
        assertThat(workspace.getSlotNodes()).hasSize(8);
    }

    @Test
    @DisplayName("Encoder erstellen belegt genau einen 1x1-Slot (auch in Reihe 0) und nutzt HardwareEncoder")
    void testCreateEncoderOnSingleSlot() {
        DmxService dmxService = Mockito.mock(DmxService.class);
        SceneService sceneService = Mockito.mock(SceneService.class);
        ChaserService chaserService = Mockito.mock(ChaserService.class);
        ProjectExplorerService explorerService = new ProjectExplorerService();
        MatrixService matrixService = new MatrixService(dmxService, sceneService, chaserService);

        MatrixWorkspaceView workspace = new MatrixWorkspaceView(matrixService, explorerService);
        workspace.updateSlotGridForSize(500.0, 300.0);

        // Encoder darf auch in Reihe 0 erstellt werden und belegt nur 1x1
        workspace.createEncoderAtSlot(0, 1, "Pan");
        assertThat(workspace.getEncoderNodes()).hasSize(1);
        assertThat(workspace.getSlotNodes()).hasSize(7); // 8 Slots - 1 belegter = 7 leere Outlines
        assertThat(workspace.getEncoderNodes().getFirst().getPrefWidth()).isEqualTo(MatrixWorkspaceView.BUTTON_SIZE);
        assertThat(workspace.getEncoderNodes().getFirst().getPrefHeight()).isEqualTo(MatrixWorkspaceView.BUTTON_SIZE);

        // Löschen gibt den 1x1-Slot wieder frei
        workspace.clearEncoderAtSlot(0, 1);
        assertThat(workspace.getEncoderNodes()).isEmpty();
        assertThat(workspace.getSlotNodes()).hasSize(8);
    }

    @Test
    @DisplayName("Wenn eine Szene aktiviert wird (z. B. durch Timeline), geht der zugehörige Matrix-Fader auf 255")
    void testSceneAppliedMovesMatrixFaderTo255() {
        DmxService dmxService = Mockito.mock(DmxService.class);
        SceneService sceneService = Mockito.mock(SceneService.class);
        ChaserService chaserService = Mockito.mock(ChaserService.class);
        ProjectExplorerService explorerService = new ProjectExplorerService();
        MatrixService matrixService = new MatrixService(dmxService, sceneService, chaserService);

        MatrixWorkspaceView workspace = new MatrixWorkspaceView(matrixService, explorerService, sceneService, chaserService);
        workspace.updateSlotGridForSize(500.0, 300.0);

        workspace.createFaderAtSlot(1, 0, "Fader");
        ExplorerItem sceneItem = new ExplorerItem("scene-1", "Red", ExplorerItemType.PRESET, false, "sun", javafx.scene.paint.Color.RED);
        explorerService.addItem(sceneItem);
        workspace.assignExplorerItemToSlot(1, 0, sceneItem);

        workspace.syncControlsForSceneLevel("scene-1", 255);

        MatrixFaderCanvas fader = workspace.getFaderNodes().getFirst().getChildren().stream()
                .filter(n -> n instanceof MatrixFaderCanvas)
                .map(n -> (MatrixFaderCanvas) n)
                .findFirst()
                .orElseThrow();
        assertThat(fader.getValue()).isEqualTo(255);

        workspace.syncControlsForSceneLevel("scene-1", 0);
        assertThat(fader.getValue()).isEqualTo(0);
    }
}
