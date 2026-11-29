package de.exit.jdmx.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-Tests für den Update-Dienst {@link UpdateService}.
 * Prüft Versionsvergleiche (SemVer) und URL-Konfigurationen.
 */
class UpdateServiceTest {

    @Test
    @DisplayName("Sollte SemVer-Versionen präzise vergleichen")
    void shouldCompareVersionsCorrectly() {
        // Neuere Versionen
        assertThat(UpdateService.isVersionNewer("v1.2.1", "1.2.0")).isTrue();
        assertThat(UpdateService.isVersionNewer("1.3.0", "1.2.0")).isTrue();
        assertThat(UpdateService.isVersionNewer("v2.0.0", "1.2.0")).isTrue();
        assertThat(UpdateService.isVersionNewer("1.2.0.1", "1.2.0")).isTrue();

        // Ältere oder gleiche Versionen
        assertThat(UpdateService.isVersionNewer("1.2.0", "1.2.0")).isFalse();
        assertThat(UpdateService.isVersionNewer("v1.2.0", "1.2.0")).isFalse();
        assertThat(UpdateService.isVersionNewer("v1.1.9", "1.2.0")).isFalse();
        assertThat(UpdateService.isVersionNewer("1.0.0", "1.2.0")).isFalse();
        assertThat(UpdateService.isVersionNewer("v0.9.0", "1.2.0")).isFalse();

        // Null-Safety & ungültige Eingaben
        assertThat(UpdateService.isVersionNewer(null, "1.2.0")).isFalse();
        assertThat(UpdateService.isVersionNewer("v1.2.0", null)).isFalse();
        assertThat(UpdateService.isVersionNewer(null, null)).isFalse();
        assertThat(UpdateService.isVersionNewer("", "")).isFalse();
    }

    @Test
    @DisplayName("Sollte korrekte Konstanten für Repository und Version besitzen")
    void shouldHaveValidRepoAndVersionConstants() {
        assertThat(UpdateService.CURRENT_VERSION).matches("^\\d+\\.\\d+\\.\\d+.*$");
        assertThat(UpdateService.isSnapshot()).isEqualTo(UpdateService.CURRENT_VERSION.contains("-SNAPSHOT"));
        assertThat(UpdateService.GITHUB_REPO).isEqualTo("exitishere42/JDMX");
        assertThat(UpdateService.API_URL).isEqualTo("https://api.github.com/repos/exitishere42/JDMX/releases/latest");
        assertThat(UpdateService.SNAPSHOT_TAG).isEqualTo("snapshot");
        assertThat(UpdateService.SNAPSHOT_API_URL).isEqualTo("https://api.github.com/repos/exitishere42/JDMX/releases/tags/snapshot");
        assertThat(UpdateService.REPO_URL).isEqualTo("https://github.com/exitishere42/JDMX");
        assertThat(UpdateService.MAVEN_RELEASES_URL).isEqualTo("https://maven.root1.de/releases");
        assertThat(UpdateService.MAVEN_SNAPSHOTS_URL).isEqualTo("https://maven.root1.de/snapshots");
        assertThat(UpdateService.MAVEN_GROUP_ID).isEqualTo("de.exit");
        assertThat(UpdateService.MAVEN_ARTIFACT_ID).isEqualTo("jdmx");
    }

    @Test
    @DisplayName("Sollte Version mit SNAPSHOT-Endung präzise mit Releases vergleichen")
    void shouldNotConsiderSameOrOlderVersionAsNewer() {
        assertThat(UpdateService.isVersionNewer("v0.35.0", "0.36.0-SNAPSHOT")).isFalse();
        assertThat(UpdateService.isVersionNewer("v0.34.0", "0.36.0-SNAPSHOT")).isFalse();
        assertThat(UpdateService.isVersionNewer("v0.36.0", "0.36.0-SNAPSHOT")).isFalse();
        assertThat(UpdateService.isVersionNewer("v0.36.1", "0.36.0-SNAPSHOT")).isTrue();
        assertThat(UpdateService.isVersionNewer("v0.37.0", "0.36.0-SNAPSHOT")).isTrue();
        assertThat(UpdateService.isVersionNewer("v1.0.0", "0.36.0-SNAPSHOT")).isTrue();
    }

    @Test
    @DisplayName("Sollte Snapshot-Aktualisierungen anhand von Zeitstempeln prüfen")
    void shouldCheckSnapshotUpdatesByTimestamp() {
        String olderTimestamp = "2026-11-28T10:00:00Z";
        String newerTimestamp = "2026-11-28T14:00:00Z";

        // Wenn remote neuer ist als lokal -> true
        assertThat(UpdateService.isSnapshotNewer(newerTimestamp, olderTimestamp, "0.36.0-SNAPSHOT")).isTrue();

        // Wenn remote und lokal derselbe Build sind (z. B. 30s Verzögerung bei GitHub Publish) -> false
        String sameBuildTimestamp = "2026-11-28T10:00:30Z";
        assertThat(UpdateService.isSnapshotNewer(sameBuildTimestamp, olderTimestamp, "0.36.0-SNAPSHOT")).isFalse();

        // Wenn remote älter ist als lokal -> false
        assertThat(UpdateService.isSnapshotNewer(olderTimestamp, newerTimestamp, "0.36.0-SNAPSHOT")).isFalse();

        // Wenn lokal ein Release läuft und remote ein Snapshot geprüft wird -> true (Wechsel auf Snapshot immer möglich)
        assertThat(UpdateService.isSnapshotNewer(olderTimestamp, newerTimestamp, "0.35.0")).isTrue();

        // Ungültige/fehlende Zeitstempel
        assertThat(UpdateService.isSnapshotNewer(null, newerTimestamp, "0.36.0-SNAPSHOT")).isFalse();
        assertThat(UpdateService.isSnapshotNewer(newerTimestamp, null, "0.36.0-SNAPSHOT")).isFalse();
    }

    @Test
    @DisplayName("Sollte Maven-spezifische Zeitstempel (lastUpdated & snapshot) korrekt parsen und vergleichen")
    void shouldParseMavenTimestampsAndCompareSnapshots() {
        // Maven lastUpdated Format: yyyyMMddHHmmss (z. B. 20261129151500)
        String mavenRemoteTimestamp = "20261129151500";
        // Lokaler ISO-8601 Zeitstempel aus version.properties (z. B. 2026-11-29T15:00:00Z)
        String localTimestamp = "2026-11-29T15:00:00Z";

        // Remote Maven Snapshot ist 15 Minuten neuer als lokal -> true
        assertThat(UpdateService.isSnapshotNewer(mavenRemoteTimestamp, localTimestamp, "0.38.0-SNAPSHOT")).isTrue();

        // Remote Maven Snapshot mit Punkt-Format: yyyyMMdd.HHmmss (z. B. 20261129.151500)
        String mavenSnapshotTimestamp = "20261129.151500";
        assertThat(UpdateService.isSnapshotNewer(mavenSnapshotTimestamp, localTimestamp, "0.38.0-SNAPSHOT")).isTrue();

        // Remote Maven Snapshot ist älter als lokal -> false
        String olderMavenTimestamp = "20261129144500";
        assertThat(UpdateService.isSnapshotNewer(olderMavenTimestamp, localTimestamp, "0.38.0-SNAPSHOT")).isFalse();

        // Remote Snapshot ist exakt oder quasi derselbe Build (30s Unterschied) -> false
        String sameBuildMavenTimestamp = "20261129150030";
        assertThat(UpdateService.isSnapshotNewer(sameBuildMavenTimestamp, localTimestamp, "0.38.0-SNAPSHOT")).isFalse();
    }

    @Test
    @DisplayName("Sollte parseTimestamp und formatDisplayTimestamp fuer alle Formate unterstuetzen")
    void shouldParseAndFormatVariousTimestampFormats() {
        // ISO-8601 UTC
        java.time.Instant isoInstant = UpdateService.parseTimestamp("2026-11-29T15:04:56Z");
        assertThat(isoInstant).isNotNull();

        // Maven lastUpdated (14 Ziffern UTC)
        java.time.Instant mavenLastUpdated = UpdateService.parseTimestamp("20261129150456");
        assertThat(mavenLastUpdated).isEqualTo(isoInstant);

        // Maven Snapshot Timestamp (yyyyMMdd.HHmmss UTC)
        java.time.Instant mavenSnapshot = UpdateService.parseTimestamp("20261129.150456");
        assertThat(mavenSnapshot).isEqualTo(isoInstant);

        // Ungültig oder leer
        assertThat(UpdateService.parseTimestamp(null)).isNull();
        assertThat(UpdateService.parseTimestamp("")).isNull();
        assertThat(UpdateService.parseTimestamp("invalid-timestamp")).isNull();

        // Formatierung in lesbaren Anzeigetext
        String displayFromIso = UpdateService.formatDisplayTimestamp("2026-11-29T15:04:56Z");
        String displayFromMaven = UpdateService.formatDisplayTimestamp("20261129150456");
        assertThat(displayFromIso).isNotEmpty();
        assertThat(displayFromIso).isEqualTo(displayFromMaven);
        assertThat(displayFromIso).matches("^\\d{2}\\.\\d{2}\\.\\d{4}, \\d{2}:\\d{2}$");

        assertThat(UpdateService.formatDisplayTimestamp(null)).isEmpty();
        assertThat(UpdateService.formatDisplayTimestamp("")).isEmpty();
    }

    @Test
    @DisplayName("Sollte Release-Wechsel aus einem Snapshot als verfügbar einstufen")
    void shouldAllowSwitchingFromSnapshotToRelease() {
        // Wer auf Snapshot ist, bekommt stabile Releases als Wechselmöglichkeit angeboten
        assertThat(UpdateService.isReleaseNewer("v0.35.0", "0.36.0-SNAPSHOT")).isTrue();
        assertThat(UpdateService.isReleaseNewer(null, "0.36.0-SNAPSHOT")).isFalse();
        assertThat(UpdateService.isReleaseNewer("", "0.36.0-SNAPSHOT")).isFalse();

        // Für normale Release-Installationen gilt striktes SemVer
        assertThat(UpdateService.isReleaseNewer("v0.35.0", "0.35.0")).isFalse();
        assertThat(UpdateService.isReleaseNewer("v0.36.0", "0.35.0")).isTrue();
    }
}
