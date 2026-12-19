package de.exit.jdmx.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import de.exit.jdmx.core.i18n.I18n;
import de.exit.jdmx.core.model.FaderDesign;
import de.exit.jdmx.core.model.UpdateChannel;
import de.exit.jdmx.core.project.model.SettingsDataDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Service für die Verwaltung und Persistierung der Profileinstellungen.
 * <p>
 * Verwaltet Anwendungs- und Profileinstellungen wie Sprache, UI-Skalierungsfaktor,
 * Vollbild beim Start, Beenden-Bestätigung, Auto-Save-Intervall, Show-Speicherverzeichnis sowie
 * die anpassbaren Tastaturkürzel.
 * Diese Einstellungen werden sowohl in einer globalen Konfigurationsdatei ({@code settings.json})
 * für den App-Start und neue Projekte gespeichert, als auch in den jeweiligen {@code *.jdmx}-Projektdateien.
 * </p>
 */
public class SettingsService {

    private static final Logger log = LoggerFactory.getLogger(SettingsService.class);

    public static final double DEFAULT_UI_SCALE = 1.0;
    public static final double MIN_UI_SCALE = 0.5;
    public static final double MAX_UI_SCALE = 2.5;

    private final ObjectMapper objectMapper;
    private final File globalConfigFile;

    private String language = "de";
    private double uiScale = DEFAULT_UI_SCALE;
    private boolean fullscreen = false;
    private boolean confirmExit = true;
    private String autoSaveInterval = "Alle 10 Minuten";
    private String defaultFolder = System.getProperty("user.home") + File.separator + "jdmx-shows";
    private String discordBotToken = System.getProperty("jdmx.discord.bot_token", System.getenv().getOrDefault("JDMX_DISCORD_BOT_TOKEN", ""));
    private String discordRecipientUserId = System.getProperty("jdmx.discord.user_id", System.getenv().getOrDefault("JDMX_DISCORD_USER_ID", ""));
    private UpdateChannel updateChannel = UpdateChannel.defaultForVersion(UpdateService.CURRENT_VERSION);
    private FaderDesign faderDesign = FaderDesign.HARDWARE;

    private final List<Consumer<Double>> uiScaleListeners = new CopyOnWriteArrayList<>();
    private final List<Consumer<UpdateChannel>> updateChannelListeners = new CopyOnWriteArrayList<>();
    private final List<Consumer<FaderDesign>> faderDesignListeners = new CopyOnWriteArrayList<>();

    /**
     * Erstellt eine neue Instanz des {@link SettingsService} mit der standardmäßigen Konfigurationsdatei.
     */
    public SettingsService() {
        this(resolveGlobalConfigFile());
    }

    /**
     * Erstellt eine Instanz mit einer spezifischen Konfigurationsdatei (z. B. für Tests).
     *
     * @param configFile Die zu verwendende Einstellungsdatei
     */
    public SettingsService(File configFile) {
        this.globalConfigFile = configFile;
        this.language = I18n.getCurrentLanguage();

        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
        this.objectMapper.enable(SerializationFeature.INDENT_OUTPUT);

        // Globale Einstellungen laden, falls Datei bereits existiert
        if (this.globalConfigFile != null && this.globalConfigFile.exists()) {
            loadGlobalSettings(null);
        }
    }

    /**
     * Ermittelt den betriebssystemspezifischen Pfad zur globalen Einstellungsdatei.
     *
     * @return Konfigurationsdatei settings.json
     */
    public static File resolveGlobalConfigFile() {
        boolean isDevEnvironment = new File("./pom.xml").exists() && new File("./src").exists();
        if (isDevEnvironment) {
            return new File("./projects/settings.json");
        }

        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("win")) {
            String appData = System.getenv("APPDATA");
            if (appData != null && !appData.isBlank()) {
                return new File(appData, "jdmx/settings.json");
            }
            return new File(System.getProperty("user.home"), "AppData/Roaming/jdmx/settings.json");
        } else {
            return new File(System.getProperty("user.home"), ".config/jdmx/settings.json");
        }
    }

    /**
     * Lädt die globalen Benutzereinstellungen aus der Konfigurationsdatei.
     *
     * @param shortcutService Der Shortcut-Service zum Importieren gespeicherter Shortcuts (optional)
     */
    public void loadGlobalSettings(ShortcutService shortcutService) {
        if (globalConfigFile == null || !globalConfigFile.exists()) {
            return;
        }
        try {
            SettingsDataDto dto = objectMapper.readValue(globalConfigFile, SettingsDataDto.class);
            applyDto(dto, shortcutService);
            log.info("Globale Einstellungen erfolgreich geladen aus {}", globalConfigFile.getAbsolutePath());
        } catch (IOException e) {
            log.warn("Konnte globale Einstellungen aus {} nicht laden: {}", globalConfigFile.getAbsolutePath(), e.getMessage());
        }
    }

    /**
     * Speichert die aktuellen Einstellungen dauerhaft in der globalen Konfigurationsdatei.
     *
     * @param shortcutService Der Shortcut-Service zum Exportieren der Shortcuts (optional)
     */
    public void saveGlobalSettings(ShortcutService shortcutService) {
        if (globalConfigFile == null) {
            return;
        }
        try {
            File parent = globalConfigFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            SettingsDataDto dto = toDto(shortcutService);
            objectMapper.writeValue(globalConfigFile, dto);
            log.info("Globale Einstellungen gespeichert in {}", globalConfigFile.getAbsolutePath());
        } catch (IOException e) {
            log.error("Fehler beim Speichern der globalen Einstellungen in {}: {}", globalConfigFile.getAbsolutePath(), e.getMessage(), e);
        }
    }

    /**
     * Erstellt ein Snapshot-DTO der aktuellen Einstellungen inklusive konfigurierter Shortcuts.
     *
     * @param shortcutService Der Shortcut-Service zur Extraktion der Belegungen
     * @return Vollständiges SettingsDataDto
     */
    public SettingsDataDto toDto(ShortcutService shortcutService) {
        return new SettingsDataDto(
                language,
                fullscreen,
                confirmExit,
                autoSaveInterval,
                defaultFolder,
                shortcutService != null ? shortcutService.exportShortcuts() : java.util.Map.of(),
                uiScale,
                discordBotToken,
                discordRecipientUserId,
                updateChannel,
                faderDesign
        );
    }

    /**
     * Wendet die im DTO gespeicherten Einstellungen auf die Anwendung an.
     *
     * @param dto             Die geladenen Einstellungen
     * @param shortcutService Der Shortcut-Service zum Einpflegen benutzerdefinierter Tasten
     */
    public void applyDto(SettingsDataDto dto, ShortcutService shortcutService) {
        if (dto == null) {
            return;
        }
        if (dto.language() != null && !dto.language().isBlank()) {
            this.language = dto.language();
            I18n.setLanguage(dto.language());
        }
        if (dto.uiScale() > 0.1) {
            setUiScale(dto.uiScale());
        }
        this.fullscreen = dto.fullscreen();
        this.confirmExit = dto.confirmExit();
        if (dto.autoSaveInterval() != null && !dto.autoSaveInterval().isBlank()) {
            this.autoSaveInterval = dto.autoSaveInterval();
        }
        if (dto.defaultFolder() != null && !dto.defaultFolder().isBlank()) {
            this.defaultFolder = dto.defaultFolder();
        }
        if (dto.discordBotToken() != null && !dto.discordBotToken().isBlank()) {
            this.discordBotToken = dto.discordBotToken();
        }
        if (dto.discordRecipientUserId() != null && !dto.discordRecipientUserId().isBlank()) {
            this.discordRecipientUserId = dto.discordRecipientUserId();
        }
        if (dto.updateChannel() != null) {
            setUpdateChannel(dto.updateChannel());
        }
        if (dto.faderDesign() != null) {
            setFaderDesign(dto.faderDesign());
        }
        if (shortcutService != null && dto.shortcuts() != null) {
            shortcutService.importShortcuts(dto.shortcuts());
        }
    }

    /**
     * Setzt alle Profileinstellungen und Shortcuts auf die Werkseinstellungen zurück.
     *
     * @param shortcutService Der Shortcut-Service zum Zurücksetzen der Tastenbelegungen
     */
    public void resetDefaults(ShortcutService shortcutService) {
        this.language = "de";
        this.uiScale = DEFAULT_UI_SCALE;
        this.fullscreen = false;
        this.confirmExit = true;
        this.autoSaveInterval = "Alle 10 Minuten";
        this.defaultFolder = System.getProperty("user.home") + File.separator + "jdmx-shows";
        setFaderDesign(FaderDesign.HARDWARE);
        I18n.setLanguage("de");
        notifyUiScaleListeners(this.uiScale);
        if (shortcutService != null) {
            shortcutService.resetAll();
        }
    }

    public double getUiScale() {
        return uiScale;
    }

    public void setUiScale(double scale) {
        double clamped = Math.max(MIN_UI_SCALE, Math.min(MAX_UI_SCALE, scale));
        if (Double.compare(this.uiScale, clamped) != 0) {
            this.uiScale = clamped;
            notifyUiScaleListeners(this.uiScale);
        }
    }

    public void addUiScaleListener(Consumer<Double> listener) {
        if (listener != null && !uiScaleListeners.contains(listener)) {
            uiScaleListeners.add(listener);
        }
    }

    public void removeUiScaleListener(Consumer<Double> listener) {
        uiScaleListeners.remove(listener);
    }

    private void notifyUiScaleListeners(double scale) {
        for (Consumer<Double> listener : uiScaleListeners) {
            try {
                listener.accept(scale);
            } catch (Exception e) {
                log.warn("Fehler im UI-Scale Listener: {}", e.getMessage());
            }
        }
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = Objects.requireNonNullElse(language, "de");
        I18n.setLanguage(this.language);
    }

    public boolean isFullscreen() {
        return fullscreen;
    }

    public void setFullscreen(boolean fullscreen) {
        this.fullscreen = fullscreen;
    }

    public boolean isConfirmExit() {
        return confirmExit;
    }

    public void setConfirmExit(boolean confirmExit) {
        this.confirmExit = confirmExit;
    }

    public String getAutoSaveInterval() {
        return autoSaveInterval;
    }

    public void setAutoSaveInterval(String autoSaveInterval) {
        this.autoSaveInterval = Objects.requireNonNullElse(autoSaveInterval, "Alle 10 Minuten");
    }

    public String getDefaultFolder() {
        return defaultFolder;
    }

    public void setDefaultFolder(String defaultFolder) {
        this.defaultFolder = Objects.requireNonNullElse(defaultFolder, System.getProperty("user.home") + File.separator + "jdmx-shows");
    }

    public String getDiscordBotToken() {
        return discordBotToken != null ? discordBotToken : "";
    }

    public void setDiscordBotToken(String discordBotToken) {
        this.discordBotToken = discordBotToken != null ? discordBotToken.trim() : "";
    }

    public String getDiscordRecipientUserId() {
        return discordRecipientUserId != null ? discordRecipientUserId : "";
    }

    public void setDiscordRecipientUserId(String discordRecipientUserId) {
        this.discordRecipientUserId = discordRecipientUserId != null ? discordRecipientUserId.trim() : "";
    }

    public UpdateChannel getUpdateChannel() {
        return updateChannel != null ? updateChannel : UpdateChannel.RELEASE;
    }

    public void setUpdateChannel(UpdateChannel updateChannel) {
        UpdateChannel newChannel = updateChannel != null ? updateChannel : UpdateChannel.RELEASE;
        if (this.updateChannel != newChannel) {
            this.updateChannel = newChannel;
            for (Consumer<UpdateChannel> listener : updateChannelListeners) {
                try {
                    listener.accept(newChannel);
                } catch (Exception e) {
                    log.error("Fehler im UpdateChannel-Listener", e);
                }
            }
        }
    }

    public void addUpdateChannelListener(Consumer<UpdateChannel> listener) {
        if (listener != null) {
            updateChannelListeners.add(listener);
        }
    }

    /**
     * Liefert das konfigurierte Fader-Design für das LightDesk.
     *
     * @return aktuelles {@link FaderDesign} (Standard {@link FaderDesign#HARDWARE})
     */
    public FaderDesign getFaderDesign() {
        return faderDesign != null ? faderDesign : FaderDesign.HARDWARE;
    }

    /**
     * Setzt das Fader-Design und benachrichtigt registrierte Listener.
     *
     * @param faderDesign neues {@link FaderDesign}
     */
    public void setFaderDesign(FaderDesign faderDesign) {
        FaderDesign newDesign = faderDesign != null ? faderDesign : FaderDesign.HARDWARE;
        if (this.faderDesign != newDesign) {
            this.faderDesign = newDesign;
            for (Consumer<FaderDesign> listener : faderDesignListeners) {
                try {
                    listener.accept(newDesign);
                } catch (Exception e) {
                    log.error("Fehler im FaderDesign-Listener", e);
                }
            }
        }
    }

    /**
     * Registriert einen Listener für Änderungen am {@link FaderDesign}.
     *
     * @param listener Callback mit neuem Design
     */
    public void addFaderDesignListener(Consumer<FaderDesign> listener) {
        if (listener != null && !faderDesignListeners.contains(listener)) {
            faderDesignListeners.add(listener);
        }
    }

    /**
     * Entfernt einen Listener für Änderungen am {@link FaderDesign}.
     *
     * @param listener zu entfernender Callback
     */
    public void removeFaderDesignListener(Consumer<FaderDesign> listener) {
        faderDesignListeners.remove(listener);
    }

    public File getGlobalConfigFile() {
        return globalConfigFile;
    }
}
