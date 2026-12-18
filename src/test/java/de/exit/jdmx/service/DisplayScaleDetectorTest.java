package de.exit.jdmx.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * Unit-Tests für {@link DisplayScaleDetector} (Windows- und Linux-OS-Skalierungserkennung).
 */
class DisplayScaleDetectorTest {

    @Test
    @DisplayName("Sollte Linux-Skalierung aus Umgebungsvariablen korrekt ermitteln")
    void shouldParseLinuxEnvironmentScale() {
        assertThat(DisplayScaleDetector.parseScaleFromEnv(Map.of("GDK_SCALE", "2"))).isCloseTo(2.0, within(0.01));
        assertThat(DisplayScaleDetector.parseScaleFromEnv(Map.of("GDK_SCALE", "2", "GDK_DPI_SCALE", "0.75"))).isCloseTo(1.5, within(0.01));
        assertThat(DisplayScaleDetector.parseScaleFromEnv(Map.of("QT_SCALE_FACTOR", "1.25"))).isCloseTo(1.25, within(0.01));
        assertThat(DisplayScaleDetector.parseScaleFromEnv(Map.of("JDMX_UI_SCALE", "1.5"))).isCloseTo(1.5, within(0.01));
        assertThat(DisplayScaleDetector.parseScaleFromEnv(Map.of())).isNull();
    }

    @Test
    @DisplayName("Sollte GNOME monitors.xml Scale bevorzugt vom primären Monitor lesen")
    void shouldParseGnomeMonitorsXmlScale() {
        String xml = """
                <monitors version="2">
                  <configuration>
                    <logicalmonitor>
                      <x>0</x>
                      <y>0</y>
                      <scale>1.25</scale>
                    </logicalmonitor>
                    <logicalmonitor>
                      <x>1920</x>
                      <y>0</y>
                      <scale>1.5</scale>
                      <primary>yes</primary>
                    </logicalmonitor>
                  </configuration>
                </monitors>
                """;
        assertThat(DisplayScaleDetector.parseMonitorsXmlScale(xml)).isCloseTo(1.5, within(0.01));

        String singleXml = "<monitors><configuration><logicalmonitor><scale>2</scale></logicalmonitor></configuration></monitors>";
        assertThat(DisplayScaleDetector.parseMonitorsXmlScale(singleXml)).isCloseTo(2.0, within(0.01));
    }

    @Test
    @DisplayName("Sollte X11 xrdb Xft.dpi und gsettings-Werte korrekt umrechnen")
    void shouldParseXrdbAndGsettings() {
        String xrdbOutput = "Xft.antialias:\t1\nXft.dpi:\t144\nXft.hinting:\t1\n";
        assertThat(DisplayScaleDetector.parseXrdbDpiScale(xrdbOutput)).isCloseTo(1.5, within(0.01));
        assertThat(DisplayScaleDetector.parseXrdbDpiScale("Xft.dpi: 96")).isCloseTo(1.0, within(0.01));

        assertThat(DisplayScaleDetector.parseGsettingsScale("1.25")).isCloseTo(1.25, within(0.01));
        assertThat(DisplayScaleDetector.parseGsettingsScale("uint32 2")).isCloseTo(2.0, within(0.01));
        assertThat(DisplayScaleDetector.parseGsettingsScale("uint32 0")).isNull();
    }

    @Test
    @DisplayName("Sollte Windows AppliedDPI sauber in einen Skalierungsfaktor umrechnen")
    void shouldParseWindowsRegistryDpi() {
        String regOutput = "\r\nHKEY_CURRENT_USER\\Control Panel\\Desktop\\WindowMetrics\r\n" +
                "    AppliedDPI    REG_DWORD    0x90\r\n";
        // 0x90 = 144 DPI -> 144 / 96 = 1.5
        assertThat(DisplayScaleDetector.parseWindowsRegDpiScale(regOutput)).isCloseTo(1.5, within(0.01));
        assertThat(DisplayScaleDetector.parseWindowsRegDpiScale("AppliedDPI REG_DWORD 120")).isCloseTo(1.25, within(0.01));
    }

    @Test
    @DisplayName("Sollte effektiven UI-Scale ohne doppelte Skalierung berechnen")
    void shouldComputeEffectiveUiScaleWithoutDoubleScaling() {
        // Windows: OS 1.5, JavaFX skaliert bereits selbst auf 1.5 -> effektiver Virtual-Scale = 1.0
        assertThat(DisplayScaleDetector.computeEffectiveUiScale(1.0, 1.5, 1.5)).isCloseTo(1.0, within(0.01));

        // Linux (XWayland/X11): OS 1.5, JavaFX liefert nur 1.0 -> effektiver Virtual-Scale = 1.5
        assertThat(DisplayScaleDetector.computeEffectiveUiScale(1.0, 1.5, 1.0)).isCloseTo(1.5, within(0.01));

        // Manuelle Benutzer-Einstellung (z. B. 1.25) bleibt immer direkt erhalten
        assertThat(DisplayScaleDetector.computeEffectiveUiScale(1.25, 1.5, 1.0)).isCloseTo(1.25, within(0.01));
    }

    @Test
    @DisplayName("Sollte auf GNOME Wayland Fractional Scaling (125%/150%) glass.gtk.uiScale=2.0 wählen")
    void shouldSelectInteger2xGtkScaleOnWaylandFractionalScaling() {
        // Debian GNOME Wayland 125% ohne xwayland-native-scaling -> Mutter skaliert 2x-XWayland auf 1.25 herunter
        assertThat(DisplayScaleDetector.resolveLinuxGtkUiScale(1.25, true, false)).isEqualTo("2.0");
        assertThat(DisplayScaleDetector.resolveLinuxGtkUiScale(1.50, true, false)).isEqualTo("2.0");

        // Bei 100% kein Override nötig
        assertThat(DisplayScaleDetector.resolveLinuxGtkUiScale(1.0, true, false)).isNull();

        // Auf X11 oder mit xwayland-native-scaling kein krummer glass.gtk.uiScale (MainWindow übernimmt 1.25x)
        assertThat(DisplayScaleDetector.resolveLinuxGtkUiScale(1.25, false, false)).isNull();
        assertThat(DisplayScaleDetector.resolveLinuxGtkUiScale(1.25, true, true)).isNull();
        assertThat(DisplayScaleDetector.resolveLinuxGtkUiScale(2.0, false, false)).isEqualTo("2.0");
    }
}
