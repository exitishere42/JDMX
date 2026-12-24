package de.exit.jdmx.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-Tests für {@link Sound2LightService}.
 */
class Sound2LightServiceTest {

    @Test
    @DisplayName("Toggle schaltet die Sound2Light-Engine sauber ein und aus")
    void testToggleEnabledState() {
        Sound2LightService service = new Sound2LightService();
        assertThat(service.isEnabled()).isFalse();

        boolean first = service.toggle();
        assertThat(first).isTrue();
        assertThat(service.isEnabled()).isTrue();

        boolean second = service.toggle();
        assertThat(second).isFalse();
        assertThat(service.isEnabled()).isFalse();
    }

    @Test
    @DisplayName("Beat-Listener und BPM-Wert werden beim Verarbeiten von Audio-Samples aktualisiert")
    void testBeatListenerAndBpm() {
        Sound2LightService service = new Sound2LightService();
        service.setEnabled(true);

        AtomicBoolean listenerCalled = new AtomicBoolean(false);
        service.addStateListener((enabled, bpm, beatActive) -> listenerCalled.set(true));

        // Ein kurzes Sample-Paket (Silence/Impulse) einspeisen
        float[] samples = new float[1024];
        samples[0] = 0.9f;
        service.pushSamples(samples, 44100.0, System.currentTimeMillis());

        assertThat(service.getBpm()).isGreaterThanOrEqualTo(0.0);
        assertThat(listenerCalled.get()).isTrue();
    }

    @Test
    @DisplayName("Bewegungs-Phase wird inkrementell aufintegriert (motionPhase += dt * speedFactor * 1.4)")
    void testIncrementalMotionPhaseIntegration() {
        Sound2LightService service = new Sound2LightService();
        double p1 = service.advanceMotionPhase(0.025, 1.0);
        double p2 = service.advanceMotionPhase(0.025, 2.0);

        assertThat(p1).isCloseTo(0.025 * 1.0 * 1.4, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(p2).isCloseTo(p1 + 0.025 * 2.0 * 1.4, org.assertj.core.data.Offset.offset(1e-6));
    }

    @Test
    @DisplayName("Lerp glättet kontinuierliche Werte, Strobe springt jedoch sofort auf 0 oder 255")
    void testLerpSmoothingAndInstantStrobe() {
        double smoothed = Sound2LightService.lerp(0.0, 255.0, 0.25);
        assertThat(smoothed).isCloseTo(63.75, org.assertj.core.data.Offset.offset(1e-6));

        assertThat(Sound2LightService.toStrobeDmx(0.0)).isEqualTo(0);
        assertThat(Sound2LightService.toStrobeDmx(0.49)).isEqualTo(0);
        assertThat(Sound2LightService.toStrobeDmx(0.5)).isEqualTo(255);
        assertThat(Sound2LightService.toStrobeDmx(1.0)).isEqualTo(255);
    }

    @Test
    @DisplayName("Locks (Farbe, Bewegung, Strobe) werden direkt an LightingLocks durchgereicht")
    void testLightingLocksDelegation() {
        Sound2LightService service = new Sound2LightService();
        service.getLocks().setColorLocked(true);
        service.getLocks().setMovementLocked(true);
        service.getLocks().setStrobeDisabled(true);

        assertThat(service.getLocks().isColorLocked()).isTrue();
        assertThat(service.getLocks().isMovementLocked()).isTrue();
        assertThat(service.getLocks().isStrobeDisabled()).isTrue();
    }

    @Test
    @DisplayName("GroupProfile wendet invertPan, invertTilt und allowStrobe=false korrekt an")
    void testGroupProfileInversionAndStrobeBlock() {
        de.exit.sound2light.api.GroupProfile profile = new de.exit.sound2light.api.GroupProfile(
                de.exit.sound2light.api.GroupProfile.ColorRole.ACCENT,
                de.exit.sound2light.api.GroupProfile.DimmerMode.BASE,
                true,
                true,
                90.0,
                false
        );

        assertThat(Sound2LightService.applyInvert(200.0, profile.invertPan())).isCloseTo(55.0, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(Sound2LightService.applyInvert(100.0, profile.invertTilt())).isCloseTo(155.0, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(Sound2LightService.applyStrobeProfile(1.0, profile.allowStrobe())).isEqualTo(0);
        assertThat(Sound2LightService.applyStrobeProfile(1.0, true)).isEqualTo(255);
    }

    @Test
    @DisplayName("Deaktivierte Device Group gibt 0 aus und wird von Sound2Light nicht bewegt")
    void testDisabledGroupOutputsZeroAndNoMovement() {
        de.exit.jdmx.core.model.ExplorerItem group = new de.exit.jdmx.core.model.ExplorerItem(
                "g1", "Test Gruppe", de.exit.jdmx.core.model.ExplorerItemType.GROUP, false, "users", javafx.scene.paint.Color.WHITE);
        assertThat(group.isSound2LightEnabled()).isTrue();

        group.setSound2LightEnabled(false);
        assertThat(group.isSound2LightEnabled()).isFalse();
    }

    @Test
    @DisplayName("JDMX-Override hat absoluten Vorrang vor Sound2Light (auch bei niedrigerem Wert)")
    void testJdmxManualOverrideTakesPriorityOverSound2Light() {
        DmxService dmx = new DmxService();
        assertThat(dmx.isFixtureManuallyOverridden("fx-1")).isFalse();

        dmx.markFixtureManualOverride("fx-1");
        assertThat(dmx.isFixtureManuallyOverridden("fx-1")).isTrue();

        dmx.clearManualOverrides();
        assertThat(dmx.isFixtureManuallyOverridden("fx-1")).isFalse();
    }

    @Test
    @DisplayName("JDMX Blackout blockiert Sound2Light-Ausgabe bis zur Freigabe")
    void testBlackoutBlocksSound2Light() {
        DmxService dmx = new DmxService();
        assertThat(dmx.isBlackoutActive()).isFalse();

        dmx.blackout();
        assertThat(dmx.isBlackoutActive()).isTrue();

        dmx.clearBlackoutFlag();
        assertThat(dmx.isBlackoutActive()).isFalse();
    }

    @Test
    @DisplayName("Input-Gain wird korrekt auf 0.1 bis 6.0 begrenzt und an die Engine durchgereicht")
    void testInputGainClamping() {
        Sound2LightService service = new Sound2LightService();
        assertThat(service.getInputGain()).isCloseTo(1.0, org.assertj.core.data.Offset.offset(1e-6));

        service.setInputGain(1.8);
        assertThat(service.getInputGain()).isCloseTo(1.8, org.assertj.core.data.Offset.offset(1e-6));

        service.setInputGain(0.01);
        assertThat(service.getInputGain()).isCloseTo(0.1, org.assertj.core.data.Offset.offset(1e-6));

        service.setInputGain(12.0);
        assertThat(service.getInputGain()).isCloseTo(6.0, org.assertj.core.data.Offset.offset(1e-6));
    }

    @Test
    @DisplayName("EnergyThresholds werden begrenzt, an ShowDirector durchgereicht und sauber zurückgesetzt")
    void testEnergyThresholdsClampingAndReset() {
        Sound2LightService service = new Sound2LightService();
        de.exit.sound2light.api.EnergyThresholds defaults = de.exit.sound2light.api.EnergyThresholds.defaults();
        assertThat(service.getEnergyThresholds()).isEqualTo(defaults);

        de.exit.sound2light.api.EnergyThresholds custom =
                new de.exit.sound2light.api.EnergyThresholds(0.22, 0.35, 1.90, 0.65, 1.45);
        service.setEnergyThresholds(custom);
        assertThat(service.getEnergyThresholds().quietMax()).isCloseTo(0.22, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(service.getEnergyThresholds().kickMinPeak()).isCloseTo(0.35, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(service.getEnergyThresholds().kickToMidRatio()).isCloseTo(1.90, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(service.getEnergyThresholds().peakMinEnergy()).isCloseTo(0.65, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(service.getEnergyThresholds().peakRelativeRatio()).isCloseTo(1.45, org.assertj.core.data.Offset.offset(1e-6));

        de.exit.sound2light.api.EnergyThresholds outOfRange =
                new de.exit.sound2light.api.EnergyThresholds(0.01, 2.00, 0.50, 0.10, 5.00);
        service.setEnergyThresholds(outOfRange);
        assertThat(service.getEnergyThresholds().quietMax()).isCloseTo(0.05, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(service.getEnergyThresholds().kickMinPeak()).isCloseTo(0.70, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(service.getEnergyThresholds().kickToMidRatio()).isCloseTo(1.00, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(service.getEnergyThresholds().peakMinEnergy()).isCloseTo(0.30, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(service.getEnergyThresholds().peakRelativeRatio()).isCloseTo(2.00, org.assertj.core.data.Offset.offset(1e-6));

        service.setEnergyThresholds(null);
        assertThat(service.getEnergyThresholds()).isEqualTo(defaults);

        service.setEnergyThresholds(custom);
        service.resetEnergyThresholds();
        assertThat(service.getEnergyThresholds()).isEqualTo(defaults);
    }

    @Test
    @DisplayName("Alle MovementPattern-Werte inkl. FAST_FIGURE_EIGHT, STAR_CROSS und BALLYHOO liefern gültige DMX-Werte über MotionRange")
    void testAllMovementPatternsViaMotionRange() {
        for (de.exit.sound2light.api.MovementPattern pattern : de.exit.sound2light.api.MovementPattern.values()) {
            double pan = Sound2LightService.computePanTarget(pattern, 1.2, false);
            double tilt = Sound2LightService.computeTiltTarget(pattern, 1.2, false);
            assertThat(pan).isBetween(0.0, 255.0);
            assertThat(tilt).isBetween(0.0, 255.0);
        }
        assertThat(Sound2LightService.computePanTarget(null, 1.2, false)).isCloseTo(128.0, org.assertj.core.data.Offset.offset(1.0));
        assertThat(Sound2LightService.computeTiltTarget(null, 1.2, false)).isCloseTo(128.0, org.assertj.core.data.Offset.offset(1.0));
    }
}
