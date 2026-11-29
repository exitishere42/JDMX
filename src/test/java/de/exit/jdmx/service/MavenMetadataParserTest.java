package de.exit.jdmx.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-Tests für den Maven-Metadaten-Parser {@link MavenMetadataParser}.
 * Prüft das standardkonforme Parsen von Release- und Snapshot-Metadaten
 * aus Maven-Repositories (wie z. B. maven.root1.de).
 */
class MavenMetadataParserTest {

    private static final String RELEASE_METADATA_XML = """
            <?xml version="1.0" encoding="UTF-8"?>
            <metadata>
              <groupId>de.exit</groupId>
              <artifactId>jdmx</artifactId>
              <versioning>
                <latest>0.37.0</latest>
                <release>0.37.0</release>
                <versions>
                  <version>0.35.0</version>
                  <version>0.36.0</version>
                  <version>0.37.0</version>
                </versions>
                <lastUpdated>20261129141500</lastUpdated>
              </versioning>
            </metadata>
            """;

    private static final String SNAPSHOT_METADATA_XML = """
            <?xml version="1.0" encoding="UTF-8"?>
            <metadata modelVersion="1.1.0">
              <groupId>de.exit</groupId>
              <artifactId>jdmx</artifactId>
              <version>0.37.0-SNAPSHOT</version>
              <versioning>
                <snapshot>
                  <timestamp>20261129.141500</timestamp>
                  <buildNumber>1</buildNumber>
                </snapshot>
                <lastUpdated>20261129141500</lastUpdated>
                <snapshotVersions>
                  <snapshotVersion>
                    <classifier>all</classifier>
                    <extension>jar</extension>
                    <value>0.37.0-20261129.141500-1</value>
                    <updated>20261129141500</updated>
                  </snapshotVersion>
                  <snapshotVersion>
                    <classifier>changelog</classifier>
                    <extension>md</extension>
                    <value>0.37.0-20261129.141500-1</value>
                    <updated>20261129141500</updated>
                  </snapshotVersion>
                  <snapshotVersion>
                    <extension>jar</extension>
                    <value>0.37.0-20261129.141500-1</value>
                    <updated>20261129141500</updated>
                  </snapshotVersion>
                </snapshotVersions>
              </versioning>
            </metadata>
            """;

    @Test
    @DisplayName("Sollte Release-Metadaten korrekt parsen")
    void shouldParseReleaseMetadata() {
        MavenMetadataParser.ReleaseMetadata meta = MavenMetadataParser.parseReleaseMetadata(RELEASE_METADATA_XML);

        assertThat(meta).isNotNull();
        assertThat(meta.groupId()).isEqualTo("de.exit");
        assertThat(meta.artifactId()).isEqualTo("jdmx");
        assertThat(meta.releaseVersion()).isEqualTo("0.37.0");
        assertThat(meta.latestVersion()).isEqualTo("0.37.0");
        assertThat(meta.versions()).containsExactly("0.35.0", "0.36.0", "0.37.0");
        assertThat(meta.lastUpdated()).isEqualTo("20261129141500");
    }

    @Test
    @DisplayName("Sollte Snapshot-Metadaten korrekt parsen")
    void shouldParseSnapshotMetadata() {
        MavenMetadataParser.SnapshotMetadata meta = MavenMetadataParser.parseSnapshotMetadata(SNAPSHOT_METADATA_XML);

        assertThat(meta).isNotNull();
        assertThat(meta.groupId()).isEqualTo("de.exit");
        assertThat(meta.artifactId()).isEqualTo("jdmx");
        assertThat(meta.baseVersion()).isEqualTo("0.37.0-SNAPSHOT");
        assertThat(meta.timestamp()).isEqualTo("20261129.141500");
        assertThat(meta.buildNumber()).isEqualTo(1);
        assertThat(meta.allClassifierValue()).isEqualTo("0.37.0-20261129.141500-1");
        assertThat(meta.changelogClassifierValue()).isEqualTo("0.37.0-20261129.141500-1");
        assertThat(meta.lastUpdated()).isEqualTo("20261129141500");
    }

    @Test
    @DisplayName("Sollte Artefakt-Level Metadaten aus Snapshot-Repositories korrekt parsen")
    void shouldParseArtifactLevelSnapshotMetadata() {
        String artifactMetadataXml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <metadata>
                  <groupId>de.exit</groupId>
                  <artifactId>jdmx</artifactId>
                  <versioning>
                    <versions>
                      <version>0.37.0-SNAPSHOT</version>
                      <version>0.38.0-SNAPSHOT</version>
                    </versions>
                    <lastUpdated>20261129144222</lastUpdated>
                  </versioning>
                </metadata>
                """;

        MavenMetadataParser.ReleaseMetadata meta = MavenMetadataParser.parseReleaseMetadata(artifactMetadataXml);
        assertThat(meta).isNotNull();
        assertThat(meta.versions()).containsExactly("0.37.0-SNAPSHOT", "0.38.0-SNAPSHOT");
        String latestSnapshot = meta.versions().get(meta.versions().size() - 1);
        assertThat(latestSnapshot).isEqualTo("0.38.0-SNAPSHOT");
    }

    @Test
    @DisplayName("Sollte korrekte Download-URLs für Release- und Snapshot-Artefakte generieren")
    void shouldGenerateCorrectDownloadUrls() {
        String repoUrl = "https://maven.root1.de/releases";
        String releaseJarUrl = MavenMetadataParser.buildReleaseJarUrl(repoUrl, "de.exit", "jdmx", "0.37.0");
        assertThat(releaseJarUrl).isEqualTo("https://maven.root1.de/releases/de/exit/jdmx/0.37.0/jdmx-0.37.0-all.jar");

        String releaseChangelogUrl = MavenMetadataParser.buildReleaseChangelogUrl(repoUrl, "de.exit", "jdmx", "0.37.0");
        assertThat(releaseChangelogUrl).isEqualTo("https://maven.root1.de/releases/de/exit/jdmx/0.37.0/jdmx-0.37.0-changelog.md");

        String snapshotRepoUrl = "https://maven.root1.de/snapshots";
        String snapshotJarUrl = MavenMetadataParser.buildSnapshotJarUrl(snapshotRepoUrl, "de.exit", "jdmx", "0.37.0-SNAPSHOT", "0.37.0-20261129.141500-1");
        assertThat(snapshotJarUrl).isEqualTo("https://maven.root1.de/snapshots/de/exit/jdmx/0.37.0-SNAPSHOT/jdmx-0.37.0-20261129.141500-1-all.jar");

        String snapshotChangelogUrl = MavenMetadataParser.buildSnapshotChangelogUrl(snapshotRepoUrl, "de.exit", "jdmx", "0.37.0-SNAPSHOT", "0.37.0-20261129.141500-1");
        assertThat(snapshotChangelogUrl).isEqualTo("https://maven.root1.de/snapshots/de/exit/jdmx/0.37.0-SNAPSHOT/jdmx-0.37.0-20261129.141500-1-changelog.md");
    }

    @Test
    @DisplayName("Sollte bei fehlerhaftem oder leerem XML sauber Null oder leere Metadaten zurückgeben")
    void shouldHandleMalformedOrEmptyXmlGracefully() {
        assertThat(MavenMetadataParser.parseReleaseMetadata(null)).isNull();
        assertThat(MavenMetadataParser.parseReleaseMetadata("")).isNull();
        assertThat(MavenMetadataParser.parseReleaseMetadata("<invalid></broken>")).isNull();

        assertThat(MavenMetadataParser.parseSnapshotMetadata(null)).isNull();
        assertThat(MavenMetadataParser.parseSnapshotMetadata("")).isNull();
        assertThat(MavenMetadataParser.parseSnapshotMetadata("<invalid></broken>")).isNull();
    }
}
