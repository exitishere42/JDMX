package de.exit.jdmx.core.project.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import de.exit.sound2light.api.EnergyThresholds;

/**
 * DTO zur persistenten Speicherung der globalen Sound2Light-Engine-Einstellungen in Projektdateien (*.jdmx).
 *
 * @param audioSource       Name der gewählten Audioquelle (z. B. "PC-Sound", "Standard" oder Mixer-Name)
 * @param colorLocked       {@code true}, wenn automatische Farbwechsel gesperrt sind
 * @param movementLocked    {@code true}, wenn automatische Bewegungen gesperrt sind
 * @param strobeDisabled    {@code true}, wenn automatische Strobe-Bursts deaktiviert sind
 * @param inputGain         Vorverstärkungsfaktor (0.1 bis 6.0, Standard 1.0)
 * @param quietMax          Schwellwert Quiet Max (0.05 bis 0.40, Standard 0.18)
 * @param kickMinPeak       Schwellwert Kick Min Peak (0.10 bis 0.70, Standard 0.28)
 * @param kickToMidRatio    Schwellwert Kick/Mid Ratio (1.00 bis 3.00, Standard 1.65)
 * @param peakMinEnergy     Schwellwert Peak Min Energy (0.30 bis 0.90, Standard 0.58)
 * @param peakRelativeRatio Schwellwert Peak Rel. Faktor (1.05 bis 2.00, Standard 1.35)
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Sound2LightDataDto(
        String audioSource,
        boolean colorLocked,
        boolean movementLocked,
        boolean strobeDisabled,
        Double inputGain,
        Double quietMax,
        Double kickMinPeak,
        Double kickToMidRatio,
        Double peakMinEnergy,
        Double peakRelativeRatio
) {
    /**
     * Abwärtskompatibler Konstruktor ohne expliziten Input-Gain und Schwellwerte.
     */
    public Sound2LightDataDto(String audioSource, boolean colorLocked, boolean movementLocked, boolean strobeDisabled) {
        this(audioSource, colorLocked, movementLocked, strobeDisabled, 1.0);
    }

    /**
     * Abwärtskompatibler Konstruktor ohne explizite Schwellwerte (Standard: {@link EnergyThresholds#defaults()}).
     */
    public Sound2LightDataDto(String audioSource, boolean colorLocked, boolean movementLocked, boolean strobeDisabled, Double inputGain) {
        this(
                audioSource,
                colorLocked,
                movementLocked,
                strobeDisabled,
                inputGain,
                EnergyThresholds.defaults().quietMax(),
                EnergyThresholds.defaults().kickMinPeak(),
                EnergyThresholds.defaults().kickToMidRatio(),
                EnergyThresholds.defaults().peakMinEnergy(),
                EnergyThresholds.defaults().peakRelativeRatio()
        );
    }

    /**
     * Liefert den effektiven Input-Gain (Fallback auf {@code 1.0} bei älteren Projektdateien).
     *
     * @return Verstärkungsfaktor ({@code 0.1..6.0})
     */
    public double getInputGainEffective() {
        return inputGain != null ? Math.max(0.1, Math.min(6.0, inputGain)) : 1.0;
    }

    /**
     * Liefert die effektiven {@link EnergyThresholds} (Fallback auf {@link EnergyThresholds#defaults()} bei fehlenden Feldern).
     *
     * @return begrenzte {@link EnergyThresholds}
     */
    public EnergyThresholds getEnergyThresholdsEffective() {
        EnergyThresholds d = EnergyThresholds.defaults();
        return new EnergyThresholds(
                clamp(quietMax != null ? quietMax : d.quietMax(), 0.05, 0.40),
                clamp(kickMinPeak != null ? kickMinPeak : d.kickMinPeak(), 0.10, 0.70),
                clamp(kickToMidRatio != null ? kickToMidRatio : d.kickToMidRatio(), 1.00, 3.00),
                clamp(peakMinEnergy != null ? peakMinEnergy : d.peakMinEnergy(), 0.30, 0.90),
                clamp(peakRelativeRatio != null ? peakRelativeRatio : d.peakRelativeRatio(), 1.05, 2.00)
        );
    }

    /**
     * Erstellt die Standardkonfiguration für Sound2Light.
     *
     * @return Standard-{@link Sound2LightDataDto}
     */
    public static Sound2LightDataDto defaultConfig() {
        return new Sound2LightDataDto("PC-Sound", false, false, false, 1.0);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
