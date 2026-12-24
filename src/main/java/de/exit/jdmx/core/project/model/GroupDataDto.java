package de.exit.jdmx.core.project.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import de.exit.sound2light.api.GroupProfile;

import java.util.List;

/**
 * DTO zur persistenten Speicherung von Gerätegruppen inklusive Sound2Light-{@link GroupProfile} in Projektdateien (*.jdmx).
 *
 * @param id                 Eindeutige Gruppen-ID
 * @param name               Anzeigename der Gruppe
 * @param fixtureIds         Liste der IDs zugehöriger Scheinwerfer
 * @param sound2LightEnabled {@code true}, wenn die Gruppe in Sound2Light aktiv ist (Standard: {@code true})
 * @param colorRole          Farb-Rolle ({@code PRIMARY}, {@code ACCENT}, {@code MIXED})
 * @param dimmerMode         Dimmer-Modus ({@code BASE}, {@code BEAT_PULSE}, {@code SPLIT}, {@code OFF})
 * @param invertPan          {@code true}, wenn Pan invertiert wird
 * @param invertTilt         {@code true}, wenn Tilt invertiert wird
 * @param phaseOffsetDeg     Phasenversatz in Grad (z. B. 0, 90, 180)
 * @param allowStrobe        {@code true}, wenn Strobe-Bursts erlaubt sind
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GroupDataDto(
        String id,
        String name,
        List<String> fixtureIds,
        Boolean sound2LightEnabled,
        String colorRole,
        String dimmerMode,
        Boolean invertPan,
        Boolean invertTilt,
        Double phaseOffsetDeg,
        Boolean allowStrobe
) {
    /**
     * Abwärtskompatibler Konstruktor für klassische Gerätegruppen ohne explizite Sound2Light-Profilwerte.
     *
     * @param id         Eindeutige Gruppen-ID
     * @param name       Anzeigename der Gruppe
     * @param fixtureIds Liste der IDs zugehöriger Scheinwerfer
     */
    public GroupDataDto(String id, String name, List<String> fixtureIds) {
        this(id, name, fixtureIds, true, null, null, false, false, 0.0, true);
    }

    /**
     * Gibt zurück, ob die Gruppe in Sound2Light aktiv ist (Fallback auf {@code true} bei älteren Projektdateien).
     *
     * @return effektiver Aktivierungszustand
     */
    public boolean isSound2LightEnabledEffective() {
        return sound2LightEnabled == null || sound2LightEnabled;
    }

    /**
     * Rekonstruiert das {@link GroupProfile} aus den gespeicherten Feldern (mit sicheren Fallbacks).
     *
     * @return das {@link GroupProfile}
     */
    public GroupProfile toGroupProfile() {
        GroupProfile def = GroupProfile.defaultPrimary();
        GroupProfile.ColorRole role = def.colorRole();
        if (colorRole != null) {
            try {
                role = GroupProfile.ColorRole.valueOf(colorRole);
            } catch (IllegalArgumentException ignored) {
            }
        }
        GroupProfile.DimmerMode mode = def.dimmerMode();
        if (dimmerMode != null) {
            try {
                mode = GroupProfile.DimmerMode.valueOf(dimmerMode);
            } catch (IllegalArgumentException ignored) {
            }
        }
        boolean invPan = invertPan != null && invertPan;
        boolean invTilt = invertTilt != null && invertTilt;
        double phase = phaseOffsetDeg != null ? phaseOffsetDeg : def.phaseOffsetDeg();
        boolean strobe = allowStrobe != null ? allowStrobe : def.allowStrobe();
        return new GroupProfile(role, mode, invPan, invTilt, phase, strobe);
    }
}
