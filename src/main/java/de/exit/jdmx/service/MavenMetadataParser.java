package de.exit.jdmx.service;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Parser für standardisierte {@code maven-metadata.xml}-Dateien aus Maven-Repositories.
 * <p>
 * Ermöglicht dem {@link UpdateService}, verfügbare Release- und Snapshot-Versionen
 * direkt aus einem Maven-Repository (z. B. {@code maven.root1.de}) abzufragen und
 * standardkonforme Artefakt-Download-URLs zu konstruieren.
 * </p>
 */
public final class MavenMetadataParser {

    private static final Logger LOGGER = Logger.getLogger(MavenMetadataParser.class.getName());

    private MavenMetadataParser() {
        // Utility-Klasse
    }

    /**
     * Repräsentiert geparste Maven-Release-Metadaten.
     *
     * @param groupId        Die Maven-Gruppe (z. B. "de.exit")
     * @param artifactId     Die Artefakt-ID (z. B. "jdmx")
     * @param releaseVersion Neueste Release-Version
     * @param latestVersion  Neueste Version (kann bei Repositories identisch zu releaseVersion sein)
     * @param versions       Chronologische Liste aller publizierten Versionen
     * @param lastUpdated    Zeitstempel der letzten Aktualisierung (YYYYMMDDHHMMSS)
     */
    public record ReleaseMetadata(
            String groupId,
            String artifactId,
            String releaseVersion,
            String latestVersion,
            List<String> versions,
            String lastUpdated
    ) {
    }

    /**
     * Repräsentiert geparste Maven-Snapshot-Metadaten.
     *
     * @param groupId                  Die Maven-Gruppe (z. B. "de.exit")
     * @param artifactId               Die Artefakt-ID (z. B. "jdmx")
     * @param baseVersion              Die Basis-Version (z. B. "0.37.0-SNAPSHOT")
     * @param timestamp                Der Snapshot-Zeitstempel (z. B. "20261129.141500")
     * @param buildNumber              Die Build-Nummer des Snapshots
     * @param allClassifierValue       Der konkrete Versions-String für das Fat-JAR (z. B. "0.37.0-20261129.141500-1")
     * @param changelogClassifierValue Der konkrete Versions-String für die changelog.md (oder Fallback auf allClassifierValue)
     * @param lastUpdated              Zeitstempel der letzten Aktualisierung
     */
    public record SnapshotMetadata(
            String groupId,
            String artifactId,
            String baseVersion,
            String timestamp,
            int buildNumber,
            String allClassifierValue,
            String changelogClassifierValue,
            String lastUpdated
    ) {
    }

    /**
     * Parst eine {@code maven-metadata.xml} für Release-Artefakte.
     *
     * @param xmlContent Der rohe XML-Inhalt
     * @return {@link ReleaseMetadata} oder {@code null} bei fehlerhaftem XML
     */
    public static ReleaseMetadata parseReleaseMetadata(String xmlContent) {
        if (xmlContent == null || xmlContent.isBlank()) {
            return null;
        }

        try {
            Document doc = parseXmlSafely(xmlContent);
            Element root = doc.getDocumentElement();

            String groupId = getTagText(root, "groupId");
            String artifactId = getTagText(root, "artifactId");

            Element versioning = getDirectChild(root, "versioning");
            if (versioning == null) {
                return null;
            }

            String release = getTagText(versioning, "release");
            String latest = getTagText(versioning, "latest");
            String lastUpdated = getTagText(versioning, "lastUpdated");

            List<String> versions = new ArrayList<>();
            Element versionsElem = getDirectChild(versioning, "versions");
            if (versionsElem != null) {
                NodeList versionNodes = versionsElem.getElementsByTagName("version");
                for (int i = 0; i < versionNodes.getLength(); i++) {
                    String v = versionNodes.item(i).getTextContent();
                    if (v != null && !v.isBlank()) {
                        versions.add(v.trim());
                    }
                }
            }

            return new ReleaseMetadata(
                    groupId,
                    artifactId,
                    release != null && !release.isBlank() ? release : latest,
                    latest != null && !latest.isBlank() ? latest : release,
                    Collections.unmodifiableList(versions),
                    lastUpdated
            );
        } catch (Exception e) {
            LOGGER.log(Level.FINE, "Konnte Release-Metadaten nicht parsen: " + e.getMessage());
            return null;
        }
    }

    /**
     * Parst eine {@code maven-metadata.xml} für Snapshot-Artefakte.
     *
     * @param xmlContent Der rohe XML-Inhalt
     * @return {@link SnapshotMetadata} oder {@code null} bei fehlerhaftem XML
     */
    public static SnapshotMetadata parseSnapshotMetadata(String xmlContent) {
        if (xmlContent == null || xmlContent.isBlank()) {
            return null;
        }

        try {
            Document doc = parseXmlSafely(xmlContent);
            Element root = doc.getDocumentElement();

            String groupId = getTagText(root, "groupId");
            String artifactId = getTagText(root, "artifactId");
            String version = getTagText(root, "version");

            Element versioning = getDirectChild(root, "versioning");
            if (versioning == null) {
                return null;
            }

            String lastUpdated = getTagText(versioning, "lastUpdated");
            String timestamp = "";
            int buildNumber = 0;

            Element snapshotElem = getDirectChild(versioning, "snapshot");
            if (snapshotElem != null) {
                timestamp = getTagText(snapshotElem, "timestamp");
                String bnStr = getTagText(snapshotElem, "buildNumber");
                if (bnStr != null && !bnStr.isBlank()) {
                    try {
                        buildNumber = Integer.parseInt(bnStr.trim());
                    } catch (NumberFormatException ignored) {
                    }
                }
            }

            String allClassifierValue = null;
            String changelogClassifierValue = null;
            Element snapshotVersionsElem = getDirectChild(versioning, "snapshotVersions");
            if (snapshotVersionsElem != null) {
                NodeList svNodes = snapshotVersionsElem.getElementsByTagName("snapshotVersion");
                for (int i = 0; i < svNodes.getLength(); i++) {
                    if (svNodes.item(i) instanceof Element svElem) {
                        String classifier = getTagText(svElem, "classifier");
                        String ext = getTagText(svElem, "extension");
                        String val = getTagText(svElem, "value");
                        if ("jar".equalsIgnoreCase(ext)) {
                            if ("all".equalsIgnoreCase(classifier)) {
                                allClassifierValue = val;
                            } else if (allClassifierValue == null && (classifier == null || classifier.isBlank())) {
                                allClassifierValue = val;
                            }
                        } else if ("md".equalsIgnoreCase(ext) && "changelog".equalsIgnoreCase(classifier)) {
                            changelogClassifierValue = val;
                        }
                    }
                }
            }

            if (allClassifierValue == null && version != null && !timestamp.isBlank() && buildNumber > 0) {
                String baseNum = version.replace("-SNAPSHOT", "");
                allClassifierValue = baseNum + "-" + timestamp + "-" + buildNumber;
            }

            if (changelogClassifierValue == null) {
                changelogClassifierValue = allClassifierValue;
            }

            return new SnapshotMetadata(
                    groupId,
                    artifactId,
                    version,
                    timestamp,
                    buildNumber,
                    allClassifierValue,
                    changelogClassifierValue,
                    lastUpdated
            );
        } catch (Exception e) {
            LOGGER.log(Level.FINE, "Konnte Snapshot-Metadaten nicht parsen: " + e.getMessage());
            return null;
        }
    }

    /**
     * Baut die standardmäßige Download-URL für ein Release Fat-JAR (`-all.jar`).
     *
     * @param repoBaseUrl Basis-URL des Release-Repositories (z. B. "https://maven.root1.de/releases")
     * @param groupId     Maven Group-ID (z. B. "de.exit")
     * @param artifactId  Maven Artefakt-ID (z. B. "jdmx")
     * @param version     Release-Version (z. B. "0.37.0")
     * @return Vollständige HTTPS-Download-URL
     */
    public static String buildReleaseJarUrl(String repoBaseUrl, String groupId, String artifactId, String version) {
        String cleanBase = repoBaseUrl.endsWith("/") ? repoBaseUrl.substring(0, repoBaseUrl.length() - 1) : repoBaseUrl;
        String groupPath = groupId.replace('.', '/');
        return cleanBase + "/" + groupPath + "/" + artifactId + "/" + version + "/" + artifactId + "-" + version + "-all.jar";
    }

    /**
     * Baut die standardmäßige Download-URL für das Release-Changelog (`-changelog.md`).
     *
     * @param repoBaseUrl Basis-URL des Release-Repositories (z. B. "https://maven.root1.de/releases")
     * @param groupId     Maven Group-ID (z. B. "de.exit")
     * @param artifactId  Maven Artefakt-ID (z. B. "jdmx")
     * @param version     Release-Version (z. B. "0.37.0")
     * @return Vollständige HTTPS-Download-URL für changelog.md
     */
    public static String buildReleaseChangelogUrl(String repoBaseUrl, String groupId, String artifactId, String version) {
        String cleanBase = repoBaseUrl.endsWith("/") ? repoBaseUrl.substring(0, repoBaseUrl.length() - 1) : repoBaseUrl;
        String groupPath = groupId.replace('.', '/');
        return cleanBase + "/" + groupPath + "/" + artifactId + "/" + version + "/" + artifactId + "-" + version + "-changelog.md";
    }

    /**
     * Baut die standardmäßige Download-URL für ein Snapshot Fat-JAR (`-all.jar`).
     *
     * @param repoBaseUrl    Basis-URL des Snapshot-Repositories (z. B. "https://maven.root1.de/snapshots")
     * @param groupId        Maven Group-ID (z. B. "de.exit")
     * @param artifactId     Maven Artefakt-ID (z. B. "jdmx")
     * @param baseVersion    Basis-Version (z. B. "0.37.0-SNAPSHOT")
     * @param snapshotVersion Konkreter Snapshot-Versionswert (z. B. "0.37.0-20261129.141500-1")
     * @return Vollständige HTTPS-Download-URL
     */
    public static String buildSnapshotJarUrl(String repoBaseUrl, String groupId, String artifactId, String baseVersion, String snapshotVersion) {
        String cleanBase = repoBaseUrl.endsWith("/") ? repoBaseUrl.substring(0, repoBaseUrl.length() - 1) : repoBaseUrl;
        String groupPath = groupId.replace('.', '/');
        return cleanBase + "/" + groupPath + "/" + artifactId + "/" + baseVersion + "/" + artifactId + "-" + snapshotVersion + "-all.jar";
    }

    /**
     * Baut die standardmäßige Download-URL für das Snapshot-Changelog (`-changelog.md`).
     *
     * @param repoBaseUrl     Basis-URL des Snapshot-Repositories (z. B. "https://maven.root1.de/snapshots")
     * @param groupId         Maven Group-ID (z. B. "de.exit")
     * @param artifactId      Maven Artefakt-ID (z. B. "jdmx")
     * @param baseVersion     Basis-Version (z. B. "0.37.0-SNAPSHOT")
     * @param snapshotVersion Konkreter Snapshot-Versionswert (z. B. "0.37.0-20261129.141500-1")
     * @return Vollständige HTTPS-Download-URL für changelog.md
     */
    public static String buildSnapshotChangelogUrl(String repoBaseUrl, String groupId, String artifactId, String baseVersion, String snapshotVersion) {
        String cleanBase = repoBaseUrl.endsWith("/") ? repoBaseUrl.substring(0, repoBaseUrl.length() - 1) : repoBaseUrl;
        String groupPath = groupId.replace('.', '/');
        return cleanBase + "/" + groupPath + "/" + artifactId + "/" + baseVersion + "/" + artifactId + "-" + snapshotVersion + "-changelog.md";
    }

    private static Document parseXmlSafely(String xml) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        DocumentBuilder builder = factory.newDocumentBuilder();
        return builder.parse(new InputSource(new StringReader(xml)));
    }

    private static Element getDirectChild(Element parent, String tagName) {
        NodeList list = parent.getElementsByTagName(tagName);
        return list.getLength() > 0 ? (Element) list.item(0) : null;
    }

    private static String getTagText(Element parent, String tagName) {
        Element child = getDirectChild(parent, tagName);
        return child != null ? child.getTextContent().trim() : null;
    }
}
