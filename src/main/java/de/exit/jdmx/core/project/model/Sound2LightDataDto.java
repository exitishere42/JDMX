package de.exit.jdmx.core.project.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * DTO zur persistenten Speicherung der globalen Sound2Light-Engine-Einstellungen in Projektdateien (*.jdmx).
 *
 * @param audioSource    Name der gewählten Audioquelle (z. B. "PC-Sound", "Standard" oder Mixer-Name)
 * @param colorLocked    {@code true}, wenn automatische Farbwechsel gesperrt sind
 * @param movementLocked {@code true}, wenn automatische Bewegungen gesperrt sind
 * @param strobeDisabled {@code true}, wenn automatische Strobe-Bursts deaktiviert sind
 * @param inputGain      Vorverstärkungsfaktor (0.1 bis 6.0, Standard 1.0)
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Sound2LightDataDto(
        String audioSource,
        boolean colorLocked,
        boolean movementLocked,
        boolean strobeDisabled,
        Double inputGain
) {
    /**
     * Abwärtskompatibler Konstruktor ohne expliziten Input-Gain (Standard: 1.0).
     */
    public Sound2LightDataDto(String audioSource, boolean colorLocked, boolean movementLocked, boolean strobeDisabled) {
        this(audioSource, colorLocked, movementLocked, strobeDisabled, 1.0);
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
     * Erstellt die Standardkonfiguration für Sound2Light.
     *
     * @return Standard-{@link Sound2LightDataDto}
     */
    public static Sound2LightDataDto defaultConfig() {
        return new Sound2LightDataDto("PC-Sound", false, false, false, 1.0);
    }
}
