package de.exit.jdmx.service;

import de.exit.jdmx.core.model.*;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Unit-Tests für die Berechnung des visuellen Scheinwerfer-Zustands ({@link FixtureVisualState})
 * aus dem Live-DMX-Buffer in {@link DmxService}.
 */
class DmxServiceVisualStateTest {

    private DmxService dmxService;

    @BeforeEach
    void setUp() {
        dmxService = new DmxService();
    }

    @Test
    @DisplayName("Sollte RGBWA-Fixture ohne separaten Master-Dimmer korrekt aus Farbkanälen berechnen")
    void shouldComputeVisualStateForRgbwaWithoutMasterDimmer() {
        FixtureDefinition def = new FixtureDefinition(
                "cameo-flat-pro-7", "Cameo", "FLAT PRO 7", ExplorerItemType.FIXTURE,
                List.of(new DmxMode("5 Channel RGBWA", List.of(
                        new ChannelDefinition(1, "Red", ChannelType.RED, 0, false),
                        new ChannelDefinition(2, "Green", ChannelType.GREEN, 0, false),
                        new ChannelDefinition(3, "Blue", ChannelType.BLUE, 0, false),
                        new ChannelDefinition(4, "White", ChannelType.WHITE, 0, false),
                        new ChannelDefinition(5, "Amber", ChannelType.AMBER, 0, false)
                )))
        );
        FixtureInstance cameo = new FixtureInstance("f1", "L1", def, def.getModes().get(0), 1, 1, 0, 0);

        // Halbe Helligkeit Rot (R=128) -> Dimmer ~ 0.5, Farbe = Rot
        dmxService.setChannel(0, 1, 128);
        FixtureVisualState state = dmxService.computeVisualState(cameo);
        assertThat(state.dimmer()).isCloseTo(128.0 / 255.0, within(0.01));
        assertThat(state.color().getRed()).isCloseTo(1.0, within(0.02));
        assertThat(state.color().getGreen()).isCloseTo(0.0, within(0.02));
        assertThat(state.color().getBlue()).isCloseTo(0.0, within(0.02));
        assertThat(state.strobing()).isFalse();

        // Blackout -> Dimmer 0.0
        dmxService.blackout();
        FixtureVisualState offState = dmxService.computeVisualState(cameo);
        assertThat(offState.dimmer()).isEqualTo(0.0);
    }

    @Test
    @DisplayName("Sollte RGB-Fixture mit Master-Dimmer und Strobe korrekt berechnen")
    void shouldComputeVisualStateForCobParWithMasterDimmerAndStrobe() {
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
        FixtureInstance cobPar = new FixtureInstance("f2", "COBPAR65T", def, def.getModes().get(0), 1, 43, 0, 0);

        dmxService.setChannel(0, 43, 255); // Master Dimmer 100%
        dmxService.setChannel(0, 45, 255); // Green 100%
        dmxService.setChannel(0, 47, 120); // Strobe aktiv

        FixtureVisualState state = dmxService.computeVisualState(cobPar);
        assertThat(state.dimmer()).isCloseTo(1.0, within(0.01));
        assertThat(state.color().getGreen()).isCloseTo(1.0, within(0.01));
        assertThat(state.color().getRed()).isCloseTo(0.0, within(0.01));
        assertThat(state.strobing()).isTrue();

        // Strobe auf 0 (Open) -> strobing false
        dmxService.setChannel(0, 47, 0);
        assertThat(dmxService.computeVisualState(cobPar).strobing()).isFalse();
    }

    @Test
    @DisplayName("Sollte Dimmer-Only / Weißlicht-Fixture mit weißer Basisfarbe berechnen")
    void shouldComputeVisualStateForDimmerAndStrobeOnlyFixture() {
        FixtureDefinition def = new FixtureDefinition(
                "involight-cobpar70wh", "INVOLIGHT", "COBPAR70WH", ExplorerItemType.FIXTURE,
                List.of(new DmxMode("2 Channel", List.of(
                        new ChannelDefinition(1, "Dimmer", ChannelType.DIMMER, 0, false),
                        new ChannelDefinition(2, "Strobe", ChannelType.SHUTTER, 0, false)
                )))
        );
        FixtureInstance cobWhite = new FixtureInstance("f3", "COBPAR70WH", def, def.getModes().get(0), 1, 49, 0, 0);

        dmxService.setChannel(0, 49, 200);
        FixtureVisualState state = dmxService.computeVisualState(cobWhite);
        assertThat(state.dimmer()).isCloseTo(200.0 / 255.0, within(0.01));
        assertThat(state.color()).isEqualTo(Color.WHITE);
        assertThat(state.strobing()).isFalse();
    }

    @Test
    @DisplayName("Sollte 16-Bit Pan/Tilt korrekt in normierte Koordinaten umrechnen")
    void shouldCompute16BitPanAndTilt() {
        FixtureDefinition def = new FixtureDefinition(
                "mh", "Generic", "Moving Head", ExplorerItemType.FIXTURE,
                List.of(new DmxMode("16-Bit", List.of(
                        new ChannelDefinition(1, "Pan", ChannelType.PAN, 128, false),
                        new ChannelDefinition(2, "Pan Fine", ChannelType.PAN_FINE, 0, true),
                        new ChannelDefinition(3, "Tilt", ChannelType.TILT, 128, false),
                        new ChannelDefinition(4, "Tilt Fine", ChannelType.TILT_FINE, 0, true),
                        new ChannelDefinition(5, "Dimmer", ChannelType.DIMMER, 0, false)
                )))
        );
        FixtureInstance mh = new FixtureInstance("f4", "MH1", def, def.getModes().get(0), 1, 100, 0, 0);

        dmxService.setPosition(mh, 0.75, 0.25);
        FixtureVisualState state = dmxService.computeVisualState(mh);
        assertThat(state.pan()).isCloseTo(0.75, within(0.005));
        assertThat(state.tilt()).isCloseTo(0.25, within(0.005));
    }

    @Test
    @DisplayName("Sollte bei null-Fixture sicheren Aus-Zustand liefern")
    void shouldReturnOffStateForNullFixture() {
        assertThat(dmxService.computeVisualState(null)).isEqualTo(FixtureVisualState.off());
    }
}
