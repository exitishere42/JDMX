package de.exit.jdmx.core.project.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * DTO zur persistenten Speicherung der globalen Sound2Light-Engine-Einstellungen in Projektdateien (*.jdmx).
 *
 * @param audioSource    Name der gewählten Audioquelle (z. B. "PC-Sound", "Standard" oder Mixer-Name)
 * @param colorLocked    {@code true}, wenn automatische Farbwechsel gesperrt sind
 * @param movementLocked {@code true}, wenn automatische Bewegungen gesperrt sind
 * @param strobeDisabled {@code true}, wenn automatische Strobe-Bursts deaktiviert sind
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Sound2LightDataDto(
        String audioSource,
        boolean colorLocked,
        boolean movementLocked,
        boolean strobeDisabled
) {
    /**
     * Erstellt die Standardkonfiguration für Sound2Light.
     *
     * @return Standard-{@link Sound2LightDataDto}
     */
    public static Sound2LightDataDto defaultConfig() {
        return new Sound2LightDataDto("PC-Sound", false, false, false);
    }
}
