package de.exit.jdmx.ui.matrix;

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
            assertThat(slot.getStyleClass()).contains("matrix-slot-outline");
        });
    }
}
