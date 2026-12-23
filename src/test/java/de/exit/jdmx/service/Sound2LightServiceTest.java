package de.exit.jdmx.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit-Tests für {@link Sound2LightService}.
 */
class Sound2LightServiceTest {

    @Test
    @DisplayName("Toggle schaltet die Sound2Light-Engine sauber ein und aus")
    void testToggleEnabledState() {
        Sound2LightService service = new Sound2LightService();
        assertThat(service.isEnabled()).isFalse();

        boolean first = service.toggle();
        assertThat(first).isTrue();
        assertThat(service.isEnabled()).isTrue();

        boolean second = service.toggle();
        assertThat(second).isFalse();
        assertThat(service.isEnabled()).isFalse();
    }

    @Test
    @DisplayName("Beat-Listener und BPM-Wert werden beim Verarbeiten von Audio-Samples aktualisiert")
    void testBeatListenerAndBpm() {
        Sound2LightService service = new Sound2LightService();
        service.setEnabled(true);

        AtomicBoolean listenerCalled = new AtomicBoolean(false);
        service.addStateListener((enabled, bpm, beatActive) -> listenerCalled.set(true));

        // Ein kurzes Sample-Paket (Silence/Impulse) einspeisen
        float[] samples = new float[1024];
        samples[0] = 0.9f;
        service.pushSamples(samples, 44100.0, System.currentTimeMillis());

        assertThat(service.getBpm()).isGreaterThanOrEqualTo(0.0);
        assertThat(listenerCalled.get()).isTrue();
    }
}
