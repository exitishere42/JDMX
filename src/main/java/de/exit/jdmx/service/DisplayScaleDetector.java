package de.exit.jdmx.service;

import de.exit.jdmx.core.log.AppLogger;

import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ermittelt die systemweite HiDPI-/Anzeigeskalierung unter Windows und Linux.
 * <p>
 * Stellt sicher, dass JDMX auf hochauflösenden Displays (z. B. 150 % / 200 % unter GNOME, KDE,
 * X11 oder Windows) automatisch dieselbe Skalierung wie das Betriebssystem verwendet, ohne bei
 * bereits nativ skalierendem JavaFX doppelt zu vergrößern.
 * </p>
 */
public final class DisplayScaleDetector {

    private static final double MIN_SCALE = 0.5;
    private static final double MAX_SCALE = 2.5;
    private static final double BASE_DPI = 96.0;

    private static final Pattern LOGICAL_MONITOR_PATTERN = Pattern.compile(
            "<logicalmonitor>(.*?)</logicalmonitor>", Pattern.DOTALL);
    private static final Pattern SCALE_TAG_PATTERN = Pattern.compile(
            "<scale>\\s*([0-9]+(?:\\.[0-9]+)?)\\s*</scale>");
    private static final Pattern XRDB_DPI_PATTERN = Pattern.compile(
            "Xft\\.dpi:\\s*([0-9]+(?:\\.[0-9]+)?)");
    private static final Pattern REG_DWORD_PATTERN = Pattern.compile(
            "AppliedDPI\\s+REG_DWORD\\s+(0x[0-9a-fA-F]+|[0-9]+)");

    private static volatile Double cachedOsScale;

    private DisplayScaleDetector() {
        // Utility-Klasse
    }

    /**
     * Setzt vor dem Start von JavaFX unter Linux {@code glass.gtk.uiScale}, sofern nötig.
     * <p>
     * Auf Wayland-Systemen mit Fractional Scaling (z. B. Debian GNOME 125 % / 150 % ohne
     * {@code xwayland-native-scaling}) rendert Mutter XWayland-Fenster mit {@code 2x} und
     * skaliert sie herunter. Setzt man dort {@code glass.gtk.uiScale=2.0}, wird JDMX exakt
     * in der gewählten Systemgröße (125 % / 150 %) dargestellt statt winzig klein zu schrumpfen.
     * </p>
     */
    public static void applyNativeHiDpiDefaults() {
        String osName = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!osName.contains("linux")) {
            return;
        }
        if (System.getProperty("glass.gtk.uiScale") != null) {
            return;
        }
        double detected = detectOsScale();
        boolean wayland = isWaylandSession();
        boolean nativeXwaylandScaling = wayland && hasGnomeXwaylandNativeScaling();
        String gtkScale = resolveLinuxGtkUiScale(detected, wayland, nativeXwaylandScaling);
        if (gtkScale != null) {
            System.setProperty("glass.gtk.uiScale", gtkScale);
            AppLogger.info("[UI-SCALE] Linux OS-Skalierung=%sx (Wayland=%s, nativeXwayland=%s) -> glass.gtk.uiScale=%s",
                    String.format(Locale.US, "%.2f", detected), wayland, nativeXwaylandScaling, gtkScale);
        }
    }

    /**
     * Bestimmt den optimalen Wert für {@code glass.gtk.uiScale} unter Linux oder {@code null},
     * falls die Skalierung besser über den Virtual Viewport von {@code MainWindow} erfolgt.
     *
     * @param osScale                 Erkannte OS-Skalierung (z. B. 1.25, 1.5, 2.0)
     * @param isWayland               {@code true} bei aktiver Wayland-Session
     * @param hasXwaylandNativeScale  {@code true}, wenn Mutter {@code xwayland-native-scaling} nutzt
     * @return Wert für {@code glass.gtk.uiScale} oder {@code null}
     */
    static String resolveLinuxGtkUiScale(double osScale, boolean isWayland, boolean hasXwaylandNativeScale) {
        if (osScale <= 1.01) {
            return null;
        }
        if (osScale >= 1.95) {
            return String.format(Locale.US, "%.1f", (double) Math.round(osScale));
        }
        if (isWayland && !hasXwaylandNativeScale) {
            return "2.0";
        }
        return null;
    }

    private static boolean isWaylandSession() {
        String waylandDisplay = System.getenv("WAYLAND_DISPLAY");
        String sessionType = System.getenv("XDG_SESSION_TYPE");
        return (waylandDisplay != null && !waylandDisplay.isBlank())
                || "wayland".equalsIgnoreCase(sessionType);
    }

    private static boolean hasGnomeXwaylandNativeScaling() {
        String features = runQuickCommand("gsettings", "get", "org.gnome.mutter", "experimental-features");
        return features != null && features.contains("xwayland-native-scaling");
    }

    /**
     * Ermittelt die aktuell im Betriebssystem eingestellte Anzeigeskalierung (gecached).
     *
     * @return Skalierungsfaktor (z. B. {@code 1.0}, {@code 1.25}, {@code 1.5}, {@code 2.0})
     */
    public static double detectOsScale() {
        Double existing = cachedOsScale;
        if (existing != null) {
            return existing;
        }
        double detected = detectOsScaleUncached();
        cachedOsScale = detected;
        return detected;
    }

    private static double detectOsScaleUncached() {
        String osName = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (osName.contains("win")) {
            return detectWindowsScale();
        }
        if (osName.contains("linux")) {
            return detectLinuxScale();
        }
        return 1.0;
    }

    /**
     * Berechnet den effektiven Virtual-Viewport-Skalierungsfaktor für {@code MainWindow},
     * ohne bei bereits aktivem JavaFX-HiDPI doppelt zu skalieren.
     *
     * @param configuredScale   In den JDMX-Einstellungen gewählte Skalierung ({@code 1.0} = Standard / OS-Skalierung)
     * @param osTargetScale     Vom Betriebssystem gewünschte Skalierung
     * @param javafxOutputScale Von JavaFX bereits angewandter {@code Screen.getOutputScaleX()}-Faktor
     * @return Effektiver Faktor für {@code Scale}-Transform in {@code MainWindow}
     */
    public static double computeEffectiveUiScale(double configuredScale, double osTargetScale, double javafxOutputScale) {
        double safeConfig = clampScale(configuredScale);
        double safeOs = clampScale(osTargetScale > 0.1 ? osTargetScale : 1.0);
        double safeFx = javafxOutputScale > 0.1 ? javafxOutputScale : 1.0;

        // Nur im Standardmodus (100% / 1.0) automatisch an OS-Skalierung angleichen,
        // falls JavaFX (typisch unter Linux X11/XWayland) noch bei ~1.0 steht.
        if (Math.abs(safeConfig - 1.0) < 0.001 && safeOs > 1.01 && safeFx <= 1.05) {
            return clampScale(safeOs / safeFx);
        }
        return safeConfig;
    }

    private static double detectWindowsScale() {
        if (!GraphicsEnvironment.isHeadless()) {
            try {
                int dpi = Toolkit.getDefaultToolkit().getScreenResolution();
                if (dpi >= 96) {
                    return clampScale(dpi / BASE_DPI);
                }
            } catch (Throwable ignored) {
                // Fallback auf Registry
            }
        }
        String regOut = runQuickCommand("reg", "query",
                "HKCU\\Control Panel\\Desktop\\WindowMetrics", "/v", "AppliedDPI");
        Double regScale = parseWindowsRegDpiScale(regOut);
        return regScale != null ? clampScale(regScale) : 1.0;
    }

    private static double detectLinuxScale() {
        Double envScale = parseScaleFromEnv(System.getenv());
        if (envScale != null) {
            return clampScale(envScale);
        }

        try {
            Path monitorsXml = Path.of(System.getProperty("user.home"), ".config", "monitors.xml");
            if (Files.isRegularFile(monitorsXml)) {
                String xml = Files.readString(monitorsXml, StandardCharsets.UTF_8);
                Double monitorsScale = parseMonitorsXmlScale(xml);
                if (monitorsScale != null) {
                    return clampScale(monitorsScale);
                }
            }
        } catch (Exception ignored) {
            // Weiter mit gsettings / xrdb
        }

        Double textScaling = parseGsettingsScale(
                runQuickCommand("gsettings", "get", "org.gnome.desktop.interface", "text-scaling-factor"));
        Double intScaling = parseGsettingsScale(
                runQuickCommand("gsettings", "get", "org.gnome.desktop.interface", "scaling-factor"));
        if (intScaling != null && intScaling > 1.01) {
            return clampScale(intScaling * (textScaling != null ? textScaling : 1.0));
        }
        if (textScaling != null && Math.abs(textScaling - 1.0) > 0.01) {
            return clampScale(textScaling);
        }

        Double xrdbScale = parseXrdbDpiScale(runQuickCommand("xrdb", "-query"));
        if (xrdbScale != null) {
            return clampScale(xrdbScale);
        }

        return 1.0;
    }

    /**
     * Liest einen Linux-Skalierungsfaktor aus typischen Umgebungsvariablen.
     *
     * @param env Map der Umgebungsvariablen
     * @return Erkannter Faktor oder {@code null}
     */
    static Double parseScaleFromEnv(Map<String, String> env) {
        if (env == null || env.isEmpty()) {
            return null;
        }
        Double custom = parsePositiveDouble(env.get("JDMX_UI_SCALE"));
        if (custom != null) {
            return custom;
        }
        Double gdkScale = parsePositiveDouble(env.get("GDK_SCALE"));
        Double gdkDpi = parsePositiveDouble(env.get("GDK_DPI_SCALE"));
        if (gdkScale != null || gdkDpi != null) {
            return (gdkScale != null ? gdkScale : 1.0) * (gdkDpi != null ? gdkDpi : 1.0);
        }
        return parsePositiveDouble(env.get("QT_SCALE_FACTOR"));
    }

    /**
     * Parst die Anzeigeskalierung aus GNOME {@code ~/.config/monitors.xml} (bevorzugt den primären Monitor).
     *
     * @param xml Inhalt der {@code monitors.xml}
     * @return Skalierungsfaktor oder {@code null}
     */
    static Double parseMonitorsXmlScale(String xml) {
        if (xml == null || xml.isBlank()) {
            return null;
        }
        Double firstScale = null;
        Matcher monitorMatcher = LOGICAL_MONITOR_PATTERN.matcher(xml);
        while (monitorMatcher.find()) {
            String block = monitorMatcher.group(1);
            Matcher scaleMatcher = SCALE_TAG_PATTERN.matcher(block);
            if (scaleMatcher.find()) {
                Double value = parsePositiveDouble(scaleMatcher.group(1));
                if (value != null) {
                    if (block.contains("<primary>yes</primary>")) {
                        return value;
                    }
                    if (firstScale == null) {
                        firstScale = value;
                    }
                }
            }
        }
        return firstScale;
    }

    /**
     * Parst die Ausgabe von {@code xrdb -query} nach {@code Xft.dpi}.
     *
     * @param xrdbOutput Konsolenausgabe von {@code xrdb -query}
     * @return Skalierungsfaktor relativ zu 96 DPI oder {@code null}
     */
    static Double parseXrdbDpiScale(String xrdbOutput) {
        if (xrdbOutput == null || xrdbOutput.isBlank()) {
            return null;
        }
        Matcher m = XRDB_DPI_PATTERN.matcher(xrdbOutput);
        if (m.find()) {
            Double dpi = parsePositiveDouble(m.group(1));
            if (dpi != null && dpi >= 48.0) {
                return dpi / BASE_DPI;
            }
        }
        return null;
    }

    /**
     * Parst Ausgaben von {@code gsettings get ...} (z. B. {@code 1.25} oder {@code uint32 2}).
     *
     * @param output Konsolenausgabe
     * @return Skalierungsfaktor oder {@code null} bei {@code 0} (Auto) / ungültig
     */
    static Double parseGsettingsScale(String output) {
        if (output == null || output.isBlank()) {
            return null;
        }
        String cleaned = output.trim().replace("uint32", "").trim();
        return parsePositiveDouble(cleaned);
    }

    /**
     * Parst {@code AppliedDPI} aus der Windows-Registry-Abfrage.
     *
     * @param regOutput Konsolenausgabe von {@code reg query}
     * @return Skalierungsfaktor relativ zu 96 DPI oder {@code null}
     */
    static Double parseWindowsRegDpiScale(String regOutput) {
        if (regOutput == null || regOutput.isBlank()) {
            return null;
        }
        Matcher m = REG_DWORD_PATTERN.matcher(regOutput);
        if (m.find()) {
            String raw = m.group(1);
            try {
                int dpi = raw.startsWith("0x") || raw.startsWith("0X")
                        ? Integer.parseInt(raw.substring(2), 16)
                        : Integer.parseInt(raw);
                if (dpi >= 48) {
                    return dpi / BASE_DPI;
                }
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static Double parsePositiveDouble(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            double val = Double.parseDouble(raw.trim());
            return val > 0.0 ? val : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static double clampScale(double scale) {
        return Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale));
    }

    private static String runQuickCommand(String... command) {
        try {
            Process proc = new ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .start();
            if (!proc.waitFor(750, TimeUnit.MILLISECONDS)) {
                proc.destroyForcibly();
                return null;
            }
            if (proc.exitValue() != 0) {
                return null;
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line).append('\n');
                }
                return sb.toString();
            }
        } catch (Exception ignored) {
            return null;
        }
    }
}
