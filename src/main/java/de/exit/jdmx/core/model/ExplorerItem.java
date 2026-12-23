package de.exit.jdmx.core.model;

import javafx.scene.paint.Color;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Ein Element im Project Explorer (entweder ein aufklappbarer Standard-Ordner
 * oder ein konkretes Scheinwerfer-, Gruppen-, Preset- oder Effekt-Item).
 */
public class ExplorerItem {

    private final String id;
    private String name;
    private final ExplorerItemType type;
    private final boolean standardFolder;
    private final String iconName;
    private final Color color;
    private FixtureInstance fixtureInstance;
    private java.io.File songFile;
    private final List<String> memberFixtureIds = new ArrayList<>();

    /**
     * Erstellt ein neues ExplorerItem.
     *
     * @param id             Eindeutige ID
     * @param name           Anzeigename
     * @param type           Elementtyp (z. B. FOLDER, FIXTURE, EFFECT)
     * @param standardFolder True, wenn es sich um einen unlöschbaren System-Ordner handelt
     * @param iconName       Lucide-Icon-Name
     * @param color          Farbakzent
     */
    public ExplorerItem(String id, String name, ExplorerItemType type, boolean standardFolder, String iconName, Color color) {
        this(id, name, type, standardFolder, iconName, color, null);
    }

    /**
     * Erstellt ein neues ExplorerItem mit verknüpfter Scheinwerfer-Instanz.
     *
     * @param id              Eindeutige ID
     * @param name            Anzeigename
     * @param type            Elementtyp (z. B. FOLDER, FIXTURE, EFFECT)
     * @param standardFolder  True, wenn es sich um einen unlöschbaren System-Ordner handelt
     * @param iconName        Lucide-Icon-Name
     * @param color           Farbakzent
     * @param fixtureInstance Die gepatchte DMX-Geräteinstanz oder null
     */
    public ExplorerItem(String id, String name, ExplorerItemType type, boolean standardFolder, String iconName, Color color, FixtureInstance fixtureInstance) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.name = Objects.requireNonNull(name, "name must not be null");
        this.type = Objects.requireNonNull(type, "type must not be null");
        this.standardFolder = standardFolder;
        this.iconName = iconName != null ? iconName : "circle";
        this.color = color != null ? color : Color.web("#D1D5DB");
        this.fixtureInstance = fixtureInstance;
    }

    public FixtureInstance getFixtureInstance() {
        return fixtureInstance;
    }

    public void setFixtureInstance(FixtureInstance fixtureInstance) {
        this.fixtureInstance = fixtureInstance;
    }

    /**
     * Liefert die verknüpfte Audio-Songdatei (für Elemente des Typs {@link ExplorerItemType#SONG}).
     *
     * @return die Audiodatei oder {@code null}
     */
    public java.io.File getSongFile() {
        return songFile;
    }

    /**
     * Setzt die verknüpfte Audio-Songdatei.
     *
     * @param songFile die Audiodatei
     */
    public void setSongFile(java.io.File songFile) {
        this.songFile = songFile;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = Objects.requireNonNull(name, "name must not be null");
    }

    public ExplorerItemType getType() {
        return type;
    }

    public boolean isStandardFolder() {
        return standardFolder;
    }

    public String getIconName() {
        return iconName;
    }

    public Color getColor() {
        return color;
    }

    /**
     * Liefert eine unmodifizierbare Liste aller zugeordneten Scheinwerfer-IDs (für Gruppen).
     */
    public List<String> getMemberFixtureIds() {
        return Collections.unmodifiableList(memberFixtureIds);
    }

    /**
     * Setzt die Liste der zugeordneten Scheinwerfer-IDs.
     */
    public void setMemberFixtureIds(List<String> ids) {
        memberFixtureIds.clear();
        if (ids != null) {
            memberFixtureIds.addAll(ids);
        }
    }

    /**
     * Fügt eine Scheinwerfer-ID zur Gruppe hinzu.
     */
    public void addMemberFixtureId(String id) {
        if (id != null && !memberFixtureIds.contains(id)) {
            memberFixtureIds.add(id);
        }
    }

    /**
     * Entfernt eine Scheinwerfer-ID aus der Gruppe.
     */
    public void removeMemberFixtureId(String id) {
        memberFixtureIds.remove(id);
    }

    /**
     * Prüft, ob ein bestimmter Scheinwerfer Teil der Gruppe ist.
     */
    public boolean hasMemberFixture(String id) {
        return memberFixtureIds.contains(id);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ExplorerItem that = (ExplorerItem) o;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    private de.exit.sound2light.api.GroupProfile sound2LightProfile = de.exit.sound2light.api.GroupProfile.defaultPrimary();
    private boolean sound2LightEnabled = true;

    /**
     * Gibt zurück, ob diese Device Group von der Sound2Light-Engine angesteuert wird.
     *
     * @return {@code true}, wenn aktiv; {@code false}, wenn komplett ausgeschaltet
     */
    public boolean isSound2LightEnabled() {
        return sound2LightEnabled;
    }

    /**
     * Aktiviert oder deaktiviert die Sound2Light-Steuerung für diese Device Group komplett.
     *
     * @param sound2LightEnabled {@code true} für aktiv, {@code false} für komplett aus
     */
    public void setSound2LightEnabled(boolean sound2LightEnabled) {
        this.sound2LightEnabled = sound2LightEnabled;
    }

    /**
     * Liefert das {@link de.exit.sound2light.api.GroupProfile} dieser Device Group.
     *
     * @return das Gruppenprofil (niemals {@code null})
     */
    public de.exit.sound2light.api.GroupProfile getSound2LightProfile() {
        return sound2LightProfile != null ? sound2LightProfile : de.exit.sound2light.api.GroupProfile.defaultPrimary();
    }

    /**
     * Setzt das {@link de.exit.sound2light.api.GroupProfile} dieser Device Group.
     *
     * @param sound2LightProfile das neue Gruppenprofil (Fallback auf {@code defaultPrimary()} bei {@code null})
     */
    public void setSound2LightProfile(de.exit.sound2light.api.GroupProfile sound2LightProfile) {
        this.sound2LightProfile = sound2LightProfile != null
                ? sound2LightProfile
                : de.exit.sound2light.api.GroupProfile.defaultPrimary();
    }

    @Override
    public String toString() {
        return name;
    }
}
