package de.exit.jdmx.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.exit.jdmx.Main;
import de.exit.jdmx.core.model.UpdateChannel;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Automatischer Update-Dienst für JDMX.
 * <p>
 * Prüft asynchron die neuesten Releases auf GitHub und führt bei Bedarf
 * ein plattformübergreifendes In-App-Update (Windows & Linux) durch.
 * </p>
 */
public class UpdateService {

    private static final Logger LOGGER = Logger.getLogger(UpdateService.class.getName());

    /** Feste Fallback-Version für Entwicklungsumgebungen. */
    public static final String FALLBACK_VERSION = "0.40.0-SNAPSHOT";

    /** Aktuelle Anwendungsversion (dynamisch ermittelt aus version.properties). */
    public static final String CURRENT_VERSION = resolveCurrentVersion();

    /** Build-Zeitstempel (dynamisch ermittelt aus version.properties). */
    public static final String BUILD_TIMESTAMP = resolveBuildTimestamp();

    private static final DateTimeFormatter MAVEN_LAST_UPDATED_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter MAVEN_SNAPSHOT_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd.HHmmss").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter STANDARD_DATE_TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DISPLAY_DATE_TIME_FORMAT =
            DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm").withZone(ZoneId.systemDefault());

    /**
     * Parst verschiedene Datums- und Zeitstempelformate (ISO-8601, Maven lastUpdated, Maven snapshot timestamp)
     * in ein standardisiertes {@link Instant}.
     *
     * @param raw Roher Zeitstempel-String
     * @return {@link Instant} oder {@code null}, wenn der Zeitstempel ungültig oder leer ist
     */
    public static Instant parseTimestamp(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        // 1. Maven lastUpdated (14 Ziffern, z. B. 20261129150456)
        if (trimmed.matches("^\\d{14}$")) {
            try {
                return Instant.from(MAVEN_LAST_UPDATED_FORMAT.parse(trimmed));
            } catch (Exception ignored) {
            }
        }
        // 2. Maven Snapshot Timestamp (z. B. 20261129.150456)
        if (trimmed.matches("^\\d{8}\\.\\d{6}$")) {
            try {
                return Instant.from(MAVEN_SNAPSHOT_FORMAT.parse(trimmed));
            } catch (Exception ignored) {
            }
        }
        // 3. ISO-8601 (z. B. 2026-11-29T15:04:56Z)
        try {
            return Instant.parse(trimmed);
        } catch (Exception ignored) {
        }
        // 4. Standard Date-Time (yyyy-MM-dd HH:mm:ss)
        if (trimmed.contains(" ") && trimmed.length() >= 19) {
            try {
                return Instant.from(STANDARD_DATE_TIME_FORMAT.parse(trimmed.substring(0, 19)));
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    /**
     * Formatiert einen beliebigen Zeitstempel (ISO-8601, Maven lastUpdated, etc.)
     * in ein gut lesbares Anzeigeformat ("dd.MM.yyyy, HH:mm").
     *
     * @param raw Roher Zeitstempel-String
     * @return Formatierter String oder leerer String bei ungültiger Eingabe
     */
    public static String formatDisplayTimestamp(String raw) {
        Instant instant = parseTimestamp(raw);
        if (instant == null) {
            return "";
        }
        try {
            return DISPLAY_DATE_TIME_FORMAT.format(instant);
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * Ermittelt den Build-Zeitstempel aus der gefilterten version.properties-Ressource.
     *
     * @return ISO-8601 Zeitstempel oder leerer String
     */
    private static String resolveBuildTimestamp() {
        try (InputStream is = UpdateService.class.getResourceAsStream("/de/exit/jdmx/version.properties")) {
            if (is != null) {
                java.util.Properties props = new java.util.Properties();
                props.load(is);
                String ts = props.getProperty("build.timestamp");
                if (ts != null && !ts.isBlank() && !ts.startsWith("${")) {
                    return ts.trim();
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    /**
     * Prüft, ob die aktuell laufende Anwendung ein Entwicklungs-Snapshot ist.
     *
     * @return True, wenn die Version "-SNAPSHOT" enthält
     */
    public static boolean isSnapshot() {
        return CURRENT_VERSION != null && CURRENT_VERSION.toUpperCase().contains("SNAPSHOT");
    }

    /**
     * Ermittelt die aktuelle Versionsnummer der Anwendung aus der gefilterten
     * version.properties-Ressource, dem Package-Manifest oder der Fallback-Konstante.
     *
     * @return Versionsnummer im SemVer-Format (z. B. "1.20.2")
     */
    private static String resolveCurrentVersion() {
        try (InputStream is = UpdateService.class.getResourceAsStream("/de/exit/jdmx/version.properties")) {
            if (is != null) {
                java.util.Properties props = new java.util.Properties();
                props.load(is);
                String ver = props.getProperty("version");
                if (ver != null && !ver.isBlank() && !ver.startsWith("${")) {
                    return ver.trim();
                }
            }
        } catch (Exception ignored) {
        }

        Package pkg = UpdateService.class.getPackage();
        if (pkg != null && pkg.getImplementationVersion() != null && !pkg.getImplementationVersion().isBlank()) {
            return pkg.getImplementationVersion().trim();
        }

        return FALLBACK_VERSION;
    }

    /** GitHub Repository-Bezeichnung. */
    public static final String GITHUB_REPO = "exitishere42/JDMX";

    /** GitHub Releases API Endpunkt für stabile Releases. */
    public static final String API_URL = "https://api.github.com/repos/" + GITHUB_REPO + "/releases/latest";

    /** GitHub Release Tag für kontinuierliche Snapshots. */
    public static final String SNAPSHOT_TAG = "snapshot";

    /** GitHub Releases API Endpunkt für kontinuierliche Snapshots. */
    public static final String SNAPSHOT_API_URL = "https://api.github.com/repos/" + GITHUB_REPO + "/releases/tags/" + SNAPSHOT_TAG;

    /** Web-URL des Repositories. */
    public static final String REPO_URL = "https://github.com/" + GITHUB_REPO;

    /** Basis-URL des Maven-Release-Repositories. */
    public static final String MAVEN_RELEASES_URL = "https://maven.root1.de/releases";

    /** Basis-URL des Maven-Snapshot-Repositories. */
    public static final String MAVEN_SNAPSHOTS_URL = "https://maven.root1.de/snapshots";

    /** Maven Group-ID von JDMX. */
    public static final String MAVEN_GROUP_ID = "de.exit";

    /** Maven Artefakt-ID von JDMX. */
    public static final String MAVEN_ARTIFACT_ID = "jdmx";

    /**
     * Datenmodell für Versions- und Release-Informationen von GitHub.
     */
    public record ReleaseInfo(
            String tagName,
            String name,
            String body,
            String htmlUrl,
            boolean isNewer,
            String jarDownloadUrl,
            String jarFileName,
            long jarSize,
            String appImageDownloadUrl,
            String appImageFileName,
            long appImageSize,
            String publishedAt,
            UpdateChannel channel
    ) {
        public ReleaseInfo(String tagName, String name, String body, String htmlUrl, boolean isNewer,
                           String jarDownloadUrl, String jarFileName, long jarSize,
                           String appImageDownloadUrl, String appImageFileName, long appImageSize) {
            this(tagName, name, body, htmlUrl, isNewer, jarDownloadUrl, jarFileName, jarSize,
                 appImageDownloadUrl, appImageFileName, appImageSize, "", UpdateChannel.RELEASE);
        }
    }

    /**
     * Prüft asynchron das neueste Release auf GitHub anhand des Standard-Kanals.
     *
     * @return CompletableFuture mit den Release-Informationen
     */
    public static CompletableFuture<ReleaseInfo> checkLatestRelease() {
        return checkLatestRelease(isSnapshot() ? UpdateChannel.SNAPSHOT : UpdateChannel.RELEASE);
    }

    /**
     * Prüft asynchron ein Release oder Snapshot für den angegebenen Kanal.
     * <p>
     * Fragt primär das Maven-Repository {@code maven.root1.de} ab. Schlägt dies fehl
     * oder sind noch keine Metadaten vorhanden, erfolgt ein nahtloser Fallback auf die GitHub API.
     * </p>
     *
     * @param channel Der abzufragende Update-Kanal (RELEASE oder SNAPSHOT)
     * @return CompletableFuture mit den Release-Informationen
     */
    public static CompletableFuture<ReleaseInfo> checkLatestRelease(UpdateChannel channel) {
        final UpdateChannel targetChannel = channel != null ? channel : UpdateChannel.RELEASE;

        return CompletableFuture.supplyAsync(() -> {
            try {
                ReleaseInfo mavenInfo = checkMavenRepository(targetChannel);
                if (mavenInfo != null) {
                    LOGGER.info("Update-Informationen erfolgreich vom Maven-Repository (" + targetChannel + ") bezogen: " + mavenInfo.tagName());
                    return mavenInfo;
                }
            } catch (Exception e) {
                LOGGER.log(Level.FINE, "Maven-Repository Update-Abfrage nicht erfolgreich (" + targetChannel + "): " + e.getMessage());
            }

            // Fallback auf GitHub Releases API
            return checkGitHubRelease(targetChannel);
        });
    }

    /**
     * Fragt das Maven-Repository auf maven.root1.de nach neuen Versionen ab.
     *
     * @param targetChannel Der Update-Kanal (RELEASE oder SNAPSHOT)
     * @return {@link ReleaseInfo} oder {@code null}, wenn keine Metadaten auf dem Server existieren
     */
    public static ReleaseInfo checkMavenRepository(UpdateChannel targetChannel) {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(4))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();

        String groupPath = MAVEN_GROUP_ID.replace('.', '/');

        if (targetChannel == UpdateChannel.RELEASE) {
            String metadataUrl = MAVEN_RELEASES_URL + "/" + groupPath + "/" + MAVEN_ARTIFACT_ID + "/maven-metadata.xml";
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(metadataUrl))
                        .timeout(Duration.ofSeconds(6))
                        .header("User-Agent", "jdmx-updater/" + CURRENT_VERSION)
                        .GET()
                        .build();

                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200 && response.body() != null && !response.body().isBlank()) {
                    MavenMetadataParser.ReleaseMetadata meta = MavenMetadataParser.parseReleaseMetadata(response.body());
                    if (meta != null && meta.releaseVersion() != null && !meta.releaseVersion().isBlank()) {
                        String relVer = meta.releaseVersion();
                        boolean isNewer = isReleaseNewer(relVer, CURRENT_VERSION);
                        String jarUrl = MavenMetadataParser.buildReleaseJarUrl(MAVEN_RELEASES_URL, MAVEN_GROUP_ID, MAVEN_ARTIFACT_ID, relVer);
                        String jarName = MAVEN_ARTIFACT_ID + "-" + relVer + "-all.jar";
                        String changelogUrl = MavenMetadataParser.buildReleaseChangelogUrl(MAVEN_RELEASES_URL, MAVEN_GROUP_ID, MAVEN_ARTIFACT_ID, relVer);
                        String changelog = fetchChangelog(client, changelogUrl);
                        String body = !changelog.isBlank() ? changelog : "Offizielles Release über maven.root1.de";

                        return new ReleaseInfo(
                                relVer,
                                "JDMX v" + relVer,
                                body,
                                MAVEN_RELEASES_URL,
                                isNewer,
                                jarUrl,
                                jarName,
                                0,
                                null,
                                null,
                                0,
                                meta.lastUpdated(),
                                UpdateChannel.RELEASE
                        );
                    }
                }
            } catch (Exception e) {
                LOGGER.log(Level.FINE, "Konnte Release-Metadaten von maven.root1.de nicht laden: " + e.getMessage());
            }
        } else {
            // SNAPSHOT-Kanal
            String currentBaseVersion = CURRENT_VERSION != null && CURRENT_VERSION.contains("-SNAPSHOT")
                    ? CURRENT_VERSION
                    : CURRENT_VERSION + "-SNAPSHOT";

            String targetSnapshotBaseVersion = currentBaseVersion;

            // 1. Zuerst Artefakt-Level Metadaten abrufen, um die neueste Snapshot-Basisversion zu ermitteln (z. B. 0.38.0-SNAPSHOT)
            String artifactSnapshotMetaUrl = MAVEN_SNAPSHOTS_URL + "/" + groupPath + "/" + MAVEN_ARTIFACT_ID + "/maven-metadata.xml";
            try {
                HttpRequest artRequest = HttpRequest.newBuilder()
                        .uri(URI.create(artifactSnapshotMetaUrl))
                        .timeout(Duration.ofSeconds(6))
                        .header("User-Agent", "jdmx-updater/" + CURRENT_VERSION)
                        .GET()
                        .build();

                HttpResponse<String> artResponse = client.send(artRequest, HttpResponse.BodyHandlers.ofString());
                if (artResponse.statusCode() == 200 && artResponse.body() != null && !artResponse.body().isBlank()) {
                    MavenMetadataParser.ReleaseMetadata artMeta = MavenMetadataParser.parseReleaseMetadata(artResponse.body());
                    if (artMeta != null && artMeta.versions() != null && !artMeta.versions().isEmpty()) {
                        if (artMeta.versions().size() == 1) {
                            targetSnapshotBaseVersion = artMeta.versions().get(0);
                        } else {
                            // Bei mehreren Snapshot-Versionen diejenige mit dem neuesten Zeitstempel ermitteln
                            String newestVersion = artMeta.versions().get(artMeta.versions().size() - 1);
                            Instant newestInstant = Instant.MIN;
                            for (String v : artMeta.versions()) {
                                try {
                                    String vMetaUrl = MAVEN_SNAPSHOTS_URL + "/" + groupPath + "/" + MAVEN_ARTIFACT_ID + "/" + v + "/maven-metadata.xml";
                                    HttpRequest vReq = HttpRequest.newBuilder()
                                            .uri(URI.create(vMetaUrl))
                                            .timeout(Duration.ofSeconds(4))
                                            .header("User-Agent", "jdmx-updater/" + CURRENT_VERSION)
                                            .GET()
                                            .build();
                                    HttpResponse<String> vRes = client.send(vReq, HttpResponse.BodyHandlers.ofString());
                                    if (vRes.statusCode() == 200 && vRes.body() != null) {
                                        MavenMetadataParser.SnapshotMetadata sm = MavenMetadataParser.parseSnapshotMetadata(vRes.body());
                                        if (sm != null && sm.lastUpdated() != null) {
                                            Instant ts = parseTimestamp(sm.lastUpdated());
                                            if (ts != null && ts.isAfter(newestInstant)) {
                                                newestInstant = ts;
                                                newestVersion = v;
                                            }
                                        }
                                    }
                                } catch (Exception ignored) {
                                }
                            }
                            targetSnapshotBaseVersion = newestVersion;
                        }
                    }
                }
            } catch (Exception e) {
                LOGGER.log(Level.FINE, "Konnte Artefakt-Level Metadaten nicht laden: " + e.getMessage());
            }

            // 2. Konkrete Snapshot-Build-Metadaten für die ermittelte Basisversion abrufen
            String snapshotMetadataUrl = MAVEN_SNAPSHOTS_URL + "/" + groupPath + "/" + MAVEN_ARTIFACT_ID + "/" + targetSnapshotBaseVersion + "/maven-metadata.xml";

            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(snapshotMetadataUrl))
                        .timeout(Duration.ofSeconds(6))
                        .header("User-Agent", "jdmx-updater/" + CURRENT_VERSION)
                        .GET()
                        .build();

                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200 && response.body() != null && !response.body().isBlank()) {
                    MavenMetadataParser.SnapshotMetadata meta = MavenMetadataParser.parseSnapshotMetadata(response.body());
                    if (meta != null && meta.allClassifierValue() != null && !meta.allClassifierValue().isBlank()) {
                        String snapVal = meta.allClassifierValue();
                        boolean isNewer = isSnapshotNewer(meta.lastUpdated(), BUILD_TIMESTAMP, meta.baseVersion(), CURRENT_VERSION);
                        String jarUrl = MavenMetadataParser.buildSnapshotJarUrl(MAVEN_SNAPSHOTS_URL, MAVEN_GROUP_ID, MAVEN_ARTIFACT_ID, meta.baseVersion(), snapVal);
                        String jarName = MAVEN_ARTIFACT_ID + "-" + snapVal + "-all.jar";

                        String changelogVal = (meta.changelogClassifierValue() != null && !meta.changelogClassifierValue().isBlank())
                                ? meta.changelogClassifierValue()
                                : snapVal;
                        String changelogUrl = MavenMetadataParser.buildSnapshotChangelogUrl(MAVEN_SNAPSHOTS_URL, MAVEN_GROUP_ID, MAVEN_ARTIFACT_ID, meta.baseVersion(), changelogVal);
                        String changelog = fetchChangelog(client, changelogUrl);
                        String body = !changelog.isBlank()
                                ? changelog
                                : "Entwicklungs-Snapshot über maven.root1.de (Build: " + meta.buildNumber() + ")";

                        return new ReleaseInfo(
                                meta.baseVersion(),
                                "JDMX " + meta.baseVersion() + " (Snapshot)",
                                body,
                                MAVEN_SNAPSHOTS_URL,
                                isNewer,
                                jarUrl,
                                jarName,
                                0,
                                null,
                                null,
                                0,
                                meta.lastUpdated(),
                                UpdateChannel.SNAPSHOT
                        );
                    }
                }
            } catch (Exception e) {
                LOGGER.log(Level.FINE, "Konnte Snapshot-Metadaten von maven.root1.de nicht laden: " + e.getMessage());
            }
        }
        return null;
    }

    /**
     * Lädt den Markdown-Changelog für ein Release oder Snapshot herunter.
     *
     * @param client       HTTP-Client
     * @param changelogUrl Download-URL der changelog.md
     * @return Geladener Markdown-Text oder leerer String bei Fehler
     */
    public static String fetchChangelog(HttpClient client, String changelogUrl) {
        if (client == null || changelogUrl == null || changelogUrl.isBlank()) {
            return "";
        }
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(changelogUrl))
                    .timeout(Duration.ofSeconds(4))
                    .header("User-Agent", "jdmx-updater/" + CURRENT_VERSION)
                    .GET()
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200 && response.body() != null && !response.body().isBlank()) {
                return response.body().trim();
            }
        } catch (Exception e) {
            LOGGER.log(Level.FINE, "Konnte Remote-Changelog nicht laden: " + e.getMessage());
        }
        return "";
    }

    /**
     * Fragt Releases über die GitHub REST API ab (Fallback).
     *
     * @param targetChannel Der Update-Kanal (RELEASE oder SNAPSHOT)
     * @return ReleaseInfo von GitHub
     */
    public static ReleaseInfo checkGitHubRelease(UpdateChannel targetChannel) {
        final String endpoint = targetChannel == UpdateChannel.SNAPSHOT ? SNAPSHOT_API_URL : API_URL;
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(6))
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build();

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(10))
                    .header("User-Agent", "jdmx-updater/" + CURRENT_VERSION)
                    .header("Accept", "application/vnd.github.v3+json")
                    .GET()
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("GitHub API Fehler (" + targetChannel + "): HTTP " + response.statusCode());
            }

            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(response.body());

            String tagName = root.path("tag_name").asText("");
            String name = root.path("name").asText(tagName);
            String body = root.path("body").asText("");
            String htmlUrl = root.path("html_url").asText(REPO_URL);
            String publishedAt = root.path("published_at").asText("");

            String jarUrl = null;
            String jarName = null;
            long jarSize = 0;

            String appImageUrl = null;
            String appImageName = null;
            long appImageSize = 0;

            JsonNode assets = root.path("assets");
            if (assets.isArray()) {
                for (JsonNode asset : assets) {
                    String aName = asset.path("name").asText("");
                    String aUrl = asset.path("browser_download_url").asText("");
                    long aSize = asset.path("size").asLong(0);

                    if (aName.endsWith("-all.jar") || (aName.endsWith(".jar") && !aName.contains("javadoc") && !aName.contains("sources"))) {
                        jarUrl = aUrl;
                        jarName = aName;
                        jarSize = aSize;
                    } else if (aName.endsWith(".AppImage")) {
                        appImageUrl = aUrl;
                        appImageName = aName;
                        appImageSize = aSize;
                    }
                }
            }

            boolean isNewer;
            if (targetChannel == UpdateChannel.SNAPSHOT) {
                isNewer = isSnapshotNewer(publishedAt, BUILD_TIMESTAMP, CURRENT_VERSION);
            } else {
                isNewer = isReleaseNewer(tagName, CURRENT_VERSION);
            }

            return new ReleaseInfo(
                    tagName,
                    name,
                    body,
                    htmlUrl,
                    isNewer,
                    jarUrl,
                    jarName,
                    jarSize,
                    appImageUrl,
                    appImageName,
                    appImageSize,
                    publishedAt,
                    targetChannel
            );
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Konnte GitHub Releases für Kanal " + targetChannel + " nicht abrufen: " + e.getMessage());
            throw new RuntimeException(e);
        }
    }

    /**
     * Prüft, ob ein Remote-Snapshot neuer ist als die installierte Version.
     * <p>
     * Vergleicht primär die Build-Zeitstempel: Liegt der Remote-Zeitstempel mehr als 60 Sekunden
     * nach dem lokalen Build-Zeitstempel, wird der Snapshot als neu eingestuft.
     * </p>
     *
     * @param publishedAt    Veröffentlichungszeitpunkt (ISO-8601 oder Maven lastUpdated)
     * @param localTimestamp Lokaler Build-Zeitstempel (ISO-8601 oder Maven Format)
     * @param currentVersion Aktuell installierte Version
     * @return True, wenn ein Wechsel auf den Snapshot empfohlen wird
     */
    public static boolean isSnapshotNewer(String publishedAt, String localTimestamp, String currentVersion) {
        return isSnapshotNewer(publishedAt, localTimestamp, null, currentVersion);
    }

    /**
     * Prüft, ob ein Remote-Snapshot neuer ist als die installierte Version.
     *
     * @param publishedAt    Veröffentlichungszeitpunkt (ISO-8601 oder Maven lastUpdated)
     * @param localTimestamp Lokaler Build-Zeitstempel (ISO-8601 oder Maven Format)
     * @param remoteVersion  Optionale Versionsbezeichnung des Remote-Snapshots (z. B. "0.38.0-SNAPSHOT")
     * @param currentVersion Aktuell installierte Version
     * @return True, wenn ein Wechsel auf den Snapshot empfohlen wird
     */
    public static boolean isSnapshotNewer(String publishedAt, String localTimestamp, String remoteVersion, String currentVersion) {
        if (currentVersion != null && !currentVersion.toUpperCase().contains("SNAPSHOT")) {
            // Wer ein stabiles Release installiert hat und den Snapshot-Kanal prüft,
            // soll den Snapshot immer als Update/Wechsel installieren können.
            return true;
        }

        // SemVer-Vergleich, falls Remote-Basisversion höher ist
        if (remoteVersion != null && isVersionNewer(remoteVersion, currentVersion)) {
            return true;
        }

        Instant remoteTime = parseTimestamp(publishedAt);
        Instant localTime = parseTimestamp(localTimestamp);

        if (remoteTime != null && localTime != null) {
            long secondsDiff = Duration.between(localTime, remoteTime).toSeconds();
            // Wenn der Remote-Build mehr als 60 Sekunden nach dem lokalen liegt, ist es ein neueres Snapshot-Update
            return secondsDiff > 60;
        }

        return false;
    }

    /**
     * Prüft, ob ein stabiles Release für die installierte Version ein Update oder ein sinnvoller Wechsel ist.
     *
     * @param latestTag      Neuestes Tag auf GitHub (z. B. "v0.35.0")
     * @param currentVersion Aktuell installierte Version
     * @return True, wenn das Release neuer ist oder ein Wechsel vom Snapshot auf ein stabiles Release möglich ist
     */
    public static boolean isReleaseNewer(String latestTag, String currentVersion) {
        if (latestTag == null || latestTag.isBlank()) {
            return false;
        }
        if (currentVersion != null && currentVersion.toUpperCase().contains("SNAPSHOT")) {
            // Wenn man einen Snapshot nutzt und im Release-Kanal nachsieht,
            // ist die stabile Version immer als Rollback-Wechsel verfügbar!
            return true;
        }
        return isVersionNewer(latestTag, currentVersion);
    }

    /**
     * Vergleicht zwei Versionsnummern nach SemVer (z. B. "v1.2.1" vs "1.2.0").
     *
     * @param latestTag      Neuestes Tag auf GitHub
     * @param currentVersion Aktuell installierte Version
     * @return True, wenn das neueste Tag neuer ist als die installierte Version
     */
    public static boolean isVersionNewer(String latestTag, String currentVersion) {
        if (latestTag == null || currentVersion == null) {
            return false;
        }
        String cleanLatest = latestTag.trim().replaceAll("^[^0-9]+", "");
        String cleanCurrent = currentVersion.trim().replaceAll("^[^0-9]+", "");
        if (cleanLatest.isEmpty() || cleanCurrent.isEmpty()) {
            return false;
        }

        String[] latParts = cleanLatest.split("[.\\-_]");
        String[] curParts = cleanCurrent.split("[.\\-_]");
        int len = Math.max(latParts.length, curParts.length);
        for (int i = 0; i < len; i++) {
            int l = i < latParts.length ? parsePart(latParts[i]) : 0;
            int c = i < curParts.length ? parsePart(curParts[i]) : 0;
            if (l > c) {
                return true;
            }
            if (l < c) {
                return false;
            }
        }
        return false;
    }

    private static int parsePart(String s) {
        try {
            String digits = s.replaceAll("[^0-9].*$", "");
            return digits.isEmpty() ? 0 : Integer.parseInt(digits);
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * Lädt das Update herunter und startet die Anwendung nahtlos neu.
     *
     * @param release          Release-Informationen des neuesten Updates
     * @param progressCallback Fortschrittsanzeige (0.0 bis 1.0)
     * @param statusCallback   Statustext-Meldungen
     * @return CompletableFuture des Update-Vorgangs
     */
    public static CompletableFuture<Void> performUpdate(
            ReleaseInfo release,
            Consumer<Double> progressCallback,
            Consumer<String> statusCallback
    ) {
        return CompletableFuture.runAsync(() -> {
            try {
                File codeSource;
                try {
                    codeSource = new File(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI());
                } catch (Exception e) {
                    codeSource = new File(".");
                }

                File installDir = codeSource.isDirectory() ? codeSource : codeSource.getParentFile();
                if (installDir == null) {
                    installDir = new File(".");
                }

                String appImagePath = System.getenv("APPIMAGE");
                boolean isAppImage = appImagePath != null && new File(appImagePath).exists() && release.appImageDownloadUrl() != null;
                boolean isWindows = System.getProperty("os.name").toLowerCase().contains("win");

                if (isAppImage) {
                    // Update als Linux AppImage
                    statusCallback.accept("Lade neues AppImage herunter...");
                    File targetAppImage = new File(appImagePath);
                    File tempFile = new File(targetAppImage.getParentFile(), targetAppImage.getName() + ".download");

                    downloadFile(release.appImageDownloadUrl(), tempFile, release.appImageSize(), progressCallback, statusCallback);

                    tempFile.setExecutable(true, false);
                    statusCallback.accept("Ersetze AppImage...");
                    Files.move(tempFile.toPath(), targetAppImage.toPath(), StandardCopyOption.REPLACE_EXISTING);

                    statusCallback.accept("Starte neue Version...");
                    new ProcessBuilder(targetAppImage.getAbsolutePath()).start();
                    System.exit(0);
                    return;
                }

                // Update als Fat-JAR
                if (release.jarDownloadUrl() == null) {
                    throw new IllegalStateException("Kein passendes Release-JAR in den GitHub Assets gefunden.");
                }

                statusCallback.accept("Lade Programmdatei herunter...");
                File tempJar = new File(installDir, "jdmx-update.jar");
                downloadFile(release.jarDownloadUrl(), tempJar, release.jarSize(), progressCallback, statusCallback);

                String newJarName = release.jarFileName() != null ? release.jarFileName() : "jdmx-" + release.tagName() + "-all.jar";
                File targetJar = new File(installDir, newJarName);

                if (!isWindows) {
                    // Linux / macOS: Direktes Ersetzen möglich
                    statusCallback.accept("Wende Update an...");
                    Files.copy(tempJar.toPath(), new File(installDir, "jdmx.jar").toPath(), StandardCopyOption.REPLACE_EXISTING);
                    Files.copy(tempJar.toPath(), new File(installDir, "jdmx-snapshot-all.jar").toPath(), StandardCopyOption.REPLACE_EXISTING);
                    Files.move(tempJar.toPath(), targetJar.toPath(), StandardCopyOption.REPLACE_EXISTING);

                    File runSh = new File(installDir, "run.sh");
                    if (runSh.exists()) {
                        String runScriptContent = "#!/usr/bin/env bash\n" +
                                "SCRIPT_DIR=\"$(cd \"$(dirname \"${BASH_SOURCE[0]}\")\" && pwd)\"\n" +
                                "cd \"$SCRIPT_DIR\"\n" +
                                "exec java -jar \"$SCRIPT_DIR/jdmx.jar\" \"$@\"\n";
                        Files.writeString(runSh.toPath(), runScriptContent);
                        runSh.setExecutable(true);
                        statusCallback.accept("Starte jdmx neu...");
                        new ProcessBuilder("bash", runSh.getAbsolutePath()).directory(installDir).start();
                    } else {
                        statusCallback.accept("Starte jdmx neu...");
                        new ProcessBuilder("java", "-jar", targetJar.getAbsolutePath()).directory(installDir).start();
                    }
                    System.exit(0);
                } else {
                    // Windows: Bypassen der Dateisperre über update-runner.bat
                    statusCallback.accept("Bereite Neustart vor...");
                    String runningJar = (codeSource != null && codeSource.isFile()) ? codeSource.getName() : "jdmx.jar";
                    File updateBat = new File(installDir, "update-runner.bat");
                    String batContent = "@echo off\r\n" +
                            "chcp 65001 >nul 2>&1\r\n" +
                            "timeout /t 1 /nobreak >nul\r\n" +
                            ":wait\r\n" +
                            "del /f /q \"%~dp0" + runningJar + "\" >nul 2>&1\r\n" +
                            "if exist \"%~dp0" + runningJar + "\" (\r\n" +
                            "    timeout /t 1 /nobreak >nul\r\n" +
                            "    goto wait\r\n" +
                            ")\r\n" +
                            "del /f /q \"%~dp0jdmx.jar\" >nul 2>&1\r\n" +
                            "del /f /q \"%~dp0jdmx-*-all.jar\" >nul 2>&1\r\n" +
                            "copy /y \"%~dp0jdmx-update.jar\" \"%~dp0jdmx.jar\" >nul 2>&1\r\n" +
                            "copy /y \"%~dp0jdmx-update.jar\" \"%~dp0jdmx-snapshot-all.jar\" >nul 2>&1\r\n" +
                            "move /y \"%~dp0jdmx-update.jar\" \"%~dp0" + targetJar.getName() + "\" >nul 2>&1\r\n" +
                            "if exist \"%~dp0run.bat\" (\r\n" +
                            "    start \"\" \"%~dp0run.bat\"\r\n" +
                            ") else (\r\n" +
                            "    start \"\" javaw -jar \"%~dp0jdmx.jar\"\r\n" +
                            ")\r\n" +
                            "del \"%~f0\"\r\n";

                    Files.writeString(updateBat.toPath(), batContent);
                    statusCallback.accept("Starte jdmx neu...");
                    new ProcessBuilder("cmd.exe", "/c", "start", "/b", updateBat.getAbsolutePath())
                            .directory(installDir)
                            .start();
                    System.exit(0);
                }
            } catch (Exception e) {
                LOGGER.log(Level.SEVERE, "Fehler beim Ausführen des Updates: " + e.getMessage(), e);
                throw new RuntimeException(e);
            }
        });
    }

    private static void downloadFile(
            String downloadUrl,
            File destination,
            long expectedSize,
            Consumer<Double> progressCallback,
            Consumer<String> statusCallback
    ) throws Exception {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.ALWAYS)
                .build();

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(downloadUrl))
                .header("User-Agent", "jdmx-updater/" + CURRENT_VERSION)
                .GET()
                .build();

        HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode() != 200) {
            throw new IllegalStateException("Download fehlgeschlagen: HTTP " + response.statusCode());
        }

        long totalBytes = expectedSize;
        if (totalBytes <= 0) {
            totalBytes = response.headers().firstValueAsLong("Content-Length").orElse(0);
        }

        try (InputStream in = response.body();
             FileOutputStream out = new FileOutputStream(destination)) {
            byte[] buffer = new byte[8192];
            long bytesReadTotal = 0;
            int bytesRead;

            long lastProgressUpdate = 0;
            while ((bytesRead = in.read(buffer)) != -1) {
                out.write(buffer, 0, bytesRead);
                bytesReadTotal += bytesRead;

                long now = System.currentTimeMillis();
                if (now - lastProgressUpdate > 100 || bytesReadTotal == totalBytes) {
                    lastProgressUpdate = now;
                    if (totalBytes > 0) {
                        double progress = (double) bytesReadTotal / totalBytes;
                        progressCallback.accept(progress);
                        double mbRead = bytesReadTotal / (1024.0 * 1024.0);
                        double mbTotal = totalBytes / (1024.0 * 1024.0);
                        statusCallback.accept(String.format("Lade Update herunter... (%.1f / %.1f MB - %.0f%%)", mbRead, mbTotal, progress * 100));
                    } else {
                        progressCallback.accept(-1.0);
                        double mbRead = bytesReadTotal / (1024.0 * 1024.0);
                        statusCallback.accept(String.format("Lade Update herunter... (%.1f MB)", mbRead));
                    }
                }
            }
        }
    }
}
