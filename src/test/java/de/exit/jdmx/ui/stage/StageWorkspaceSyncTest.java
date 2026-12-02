package de.exit.jdmx.ui.stage;

import de.exit.jdmx.core.model.*;
import de.exit.jdmx.service.DmxService;
import de.exit.jdmx.service.ProjectExplorerService;
import javafx.application.Platform;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Integrationstest für die Echtzeit-Synchronisation zwischen {@link DmxService}
 * und den {@link StageFixtureNode}-Icons sowie dem {@link DeviceControlDock} in {@link StageWorkspaceView}.
 */
class StageWorkspaceSyncTest {

    @BeforeAll
    static void initJavaFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Toolkit läuft bereits
        }
    }

    private static void runOnFxAndWait(Runnable action) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        final Throwable[] err = new Throwable[1];
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                err[0] = t;
            } finally {
                latch.countDown();
            }
        });
        assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
        if (err[0] != null) {
            throw new RuntimeException(err[0]);
        }
    }

    @Test
    @DisplayName("Externe DMX-Änderungen (LightDesk, Szene, Blackout) müssen Stage-Icons und Dock live aktualisieren")
    void shouldSyncStageFixtureNodesAndDockOnExternalDmxChanges() throws Exception {
        DmxService dmxService = new DmxService();
        ProjectExplorerService explorer = new ProjectExplorerService();

        FixtureDefinition def = new FixtureDefinition(
                "involight-cobpar65t", "INVOLIGHT", "COBPAR65T", ExplorerItemType.FIXTURE,
                List.of(new DmxMode("6 Channel", List.of(
                        new ChannelDefinition(1, "Master Dimmer", ChannelType.DIMMER, 0, false),
                        new ChannelDefinition(2, "Red", ChannelType.RED, 0, false),
                        new ChannelDefinition(3, "Green", ChannelType.GREEN, 0, false),
                        new ChannelDefinition(4, "Blue", ChannelType.BLUE, 0, false),
                        new ChannelDefinition(5, "Strobe", ChannelType.SHUTTER, 0, false),
                        new ChannelDefinition(6, "Internal Programs", ChannelType.EFFECT, 0, false)
                )))
        );
        FixtureInstance instance = new FixtureInstance("fix-1", "COBPAR 1", def, def.getModes().get(0), 1, 1, 100, 100);
        ExplorerItem item = new ExplorerItem("fix-1", "COBPAR 1", ExplorerItemType.FIXTURE, false, "lamp", Color.web("#60A5FA"), instance);

        final StageWorkspaceView[] viewHolder = new StageWorkspaceView[1];
        final StageFixtureNode[] nodeHolder = new StageFixtureNode[1];

        runOnFxAndWait(() -> {
            StageWorkspaceView workspace = new StageWorkspaceView(explorer, dmxService);
            viewHolder[0] = workspace;
            workspace.getStageCanvasView().placeFixture(item, 100, 100);
            nodeHolder[0] = workspace.getStageCanvasView().getPlacedFixtures().get(0);
            nodeHolder[0].setSelected(true);
        });

        // Externe DMX-Änderung simulieren (z. B. durch LightDesk-Fader, Szene oder Timeline)
        dmxService.setChannel(0, 1, 255); // Master Dimmer 100%
        dmxService.setChannel(0, 2, 0);   // Red 0
        dmxService.setChannel(0, 3, 0);   // Green 0
        dmxService.setChannel(0, 4, 255); // Blue 100%
        dmxService.setChannel(0, 5, 100); // Strobe an

        // Kurz warten bis Coalescing-Platform.runLater abgearbeitet ist
        Thread.sleep(100);

        runOnFxAndWait(() -> {
            StageFixtureNode node = nodeHolder[0];
            assertThat(node.getDimmer()).isCloseTo(1.0, within(0.01));
            assertThat(node.getBaseColor().getBlue()).isCloseTo(1.0, within(0.01));
            assertThat(node.getBaseColor().getRed()).isCloseTo(0.0, within(0.01));
            assertThat(node.isStrobing()).isTrue();
            assertThat(viewHolder[0].getControlDock().getIntensityModule().getDimmerSlider().getValue()).isCloseTo(100.0, within(0.5));
        });

        // Blackout -> Icon und Dock müssen sofort auf 0 / aus gehen
        dmxService.blackout();
        Thread.sleep(100);

        runOnFxAndWait(() -> {
            StageFixtureNode node = nodeHolder[0];
            assertThat(node.getDimmer()).isEqualTo(0.0);
            assertThat(node.isStrobing()).isFalse();
            assertThat(viewHolder[0].getControlDock().getIntensityModule().getDimmerSlider().getValue()).isCloseTo(0.0, within(0.5));
        });
    }
}
