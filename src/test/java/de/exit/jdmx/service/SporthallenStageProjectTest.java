package de.exit.jdmx.service;

import de.exit.jdmx.core.model.ChannelType;
import de.exit.jdmx.core.model.DmxMode;
import de.exit.jdmx.core.model.FixtureDefinition;
import de.exit.jdmx.core.project.model.FixtureDataDto;
import de.exit.jdmx.core.project.model.ProjectData;
import de.exit.jdmx.core.project.model.UniverseDataDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Automatisierter Validierungstest für das Sporthallen-Stage-Projekt ({@code projects/sporthallen-stage.jdmx})
 * sowie die integrierten QXF-Scheinwerferprofile.
 */
class SporthallenStageProjectTest {

    @Test
    @DisplayName("Sollte alle 6 Sporthallen-QXF-Profile mit korrekten Modi und Kanälen laden")
    void shouldLoadAllSporthallenQxfFixtures() {
        FixtureLibraryService library = new FixtureLibraryService();

        FixtureDefinition cameo = findByManufacturerAndModel(library, "Cameo", "FLAT PRO 7");
        DmxMode cameoMode = cameo.getModes().stream()
                .filter(m -> "5 Channel RGBWA".equals(m.getName()))
                .findFirst().orElseThrow();
        assertThat(cameoMode.getChannelCount()).isEqualTo(5);
        assertThat(cameoMode.getChannels().get(0).type()).isEqualTo(ChannelType.RED);
        assertThat(cameoMode.getChannels().get(4).type()).isEqualTo(ChannelType.AMBER);

        FixtureDefinition strobe = findByManufacturerAndModel(library, "EUROLIGHT", "DMX-Gigastrobe");
        DmxMode strobeMode = strobe.getModes().stream()
                .filter(m -> "2 Channel".equals(m.getName()))
                .findFirst().orElseThrow();
        assertThat(strobeMode.getChannelCount()).isEqualTo(2);

        FixtureDefinition cob65 = findByManufacturerAndModel(library, "INVOLIGHT", "COBPAR65T");
        assertThat(cob65.getModes().stream().anyMatch(m -> "6 Channel".equals(m.getName()) && m.getChannelCount() == 6)).isTrue();

        FixtureDefinition cob70 = findByManufacturerAndModel(library, "INVOLIGHT", "COBPAR70WH");
        assertThat(cob70.getModes().stream().anyMatch(m -> "2 Channel".equals(m.getName()) && m.getChannelCount() == 2)).isTrue();

        FixtureDefinition cob90 = findByManufacturerAndModel(library, "INVOLIGHT", "COBPAR90T/BK");
        assertThat(cob90.getModes().stream().anyMatch(m -> "6 Channel".equals(m.getName()) && m.getChannelCount() == 6)).isTrue();

        FixtureDefinition cob100 = findByManufacturerAndModel(library, "INVOLIGHT", "COBPAR100W");
        assertThat(cob100.getModes().stream().anyMatch(m -> "3 Channel".equals(m.getName()) && m.getChannelCount() == 3)).isTrue();
    }

    @Test
    @DisplayName("Sollte sporthallen-stage.jdmx exakt mit 21 Fixtures, Kanal 1-92, 0 Kollisionen und Art-Net Uni 0 laden")
    void shouldLoadSporthallenStageProjectWithoutAddressCollisions() throws Exception {
        File projectFile = new File("projects/sporthallen-stage.jdmx");
        assertThat(projectFile).exists();

        ProjectStorageService storage = new ProjectStorageService(new File("projects"));
        ProjectData project = storage.loadProject(projectFile);

        // 1. Art-Net & Universe 0
        assertThat(project.universes()).isNotEmpty();
        UniverseDataDto uni0 = project.universes().stream()
                .filter(u -> u.universeIndex() == 0)
                .findFirst().orElseThrow();
        assertThat(uni0.artNetNet()).isEqualTo(0);
        assertThat(uni0.artNetSubnet()).isEqualTo(0);
        assertThat(uni0.artNetUniverse()).isEqualTo(0);
        assertThat(uni0.artNetIp()).isEqualTo("127.0.0.1");
        assertThat(uni0.outputTarget()).contains("Art-Net");

        // 2. Keine Gruppen und keine Szenen (wie gewünscht)
        assertThat(project.groups()).isEmpty();
        assertThat(project.scenes()).isEmpty();

        // 3. Exakt 21 Geräte und exakte Startadressen
        List<FixtureDataDto> fixtures = project.fixtures();
        assertThat(fixtures).hasSize(21);

        int[] expectedStarts = {
                1, 6, 11, 16,
                21, 26, 31, 36,
                41,
                43, 49, 51, 57, 60, 66, 68, 70, 76, 79, 85, 87
        };
        for (int i = 0; i < 21; i++) {
            assertThat(fixtures.get(i).universe()).isEqualTo(1);
            assertThat(fixtures.get(i).startAddress()).isEqualTo(expectedStarts[i]);
        }

        // 4. Lückenlose Kollisionsprüfung über Kanäle 1..92
        FixtureLibraryService library = new FixtureLibraryService();
        Set<Integer> occupiedChannels = new HashSet<>();
        int maxChannel = 0;

        for (FixtureDataDto dto : fixtures) {
            FixtureDefinition def = findByManufacturerAndModel(library, dto.manufacturer(), dto.model());
            assertThat(def.getModel()).isNotEqualToIgnoringCase("Dimmer");
            DmxMode mode = def.getModes().stream()
                    .filter(m -> m.getName().equals(dto.modeName()))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("Mode not found: " + dto.modeName() + " for " + dto.name()));

            int footprint = mode.getChannelCount();
            for (int ch = dto.startAddress(); ch < dto.startAddress() + footprint; ch++) {
                boolean added = occupiedChannels.add(ch);
                assertThat(added)
                        .as("DMX-Adresskollision bei Kanal %d durch %s", ch, dto.name())
                        .isTrue();
                maxChannel = Math.max(maxChannel, ch);
            }
        }

        assertThat(occupiedChannels).hasSize(92);
        assertThat(maxChannel).isEqualTo(92);
    }

    private FixtureDefinition findByManufacturerAndModel(FixtureLibraryService library, String manufacturer, String model) {
        return library.getAllDefinitions().stream()
                .filter(d -> d.getManufacturer().equalsIgnoreCase(manufacturer) && d.getModel().equalsIgnoreCase(model))
                .findFirst()
                .orElseThrow(() -> new AssertionError("FixtureDefinition not found: " + manufacturer + " " + model));
    }
}
