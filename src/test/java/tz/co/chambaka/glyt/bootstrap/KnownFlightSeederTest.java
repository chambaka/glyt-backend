package tz.co.chambaka.glyt.bootstrap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tz.co.chambaka.glyt.domain.KnownFlight;
import tz.co.chambaka.glyt.domain.enums.FlightCorridor;
import tz.co.chambaka.glyt.repo.KnownFlightRepository;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KnownFlightSeederTest {

    @Mock
    KnownFlightRepository flights;

    @Test
    void skipsWhenFlightsAlreadyExist() {
        when(flights.count()).thenReturn(1L);

        new KnownFlightSeeder(flights).run();

        verify(flights).count();
        verify(flights, never()).save(any());
        verifyNoMoreInteractions(flights);
    }

    @Test
    void seedsBothCorridorsWhenEmpty() {
        when(flights.count()).thenReturn(0L);

        new KnownFlightSeeder(flights).run();

        ArgumentCaptor<KnownFlight> captor = ArgumentCaptor.forClass(KnownFlight.class);
        verify(flights, times(43)).save(captor.capture());
        List<KnownFlight> saved = captor.getAllValues();

        assertThat(saved).extracting(KnownFlight::getCorridor)
                .containsOnly(FlightCorridor.INTERNATIONAL_ARRIVAL, FlightCorridor.ZNZ);
        assertThat(saved.stream().filter(f -> f.getCorridor() == FlightCorridor.INTERNATIONAL_ARRIVAL)).hasSize(24);
        assertThat(saved.stream().filter(f -> f.getCorridor() == FlightCorridor.ZNZ)).hasSize(19);
        assertThat(saved).extracting(KnownFlight::getCode).doesNotHaveDuplicates();
        assertThat(saved).allSatisfy(f -> {
            assertThat(f.isActive()).isTrue();
            assertThat(f.getCode()).isNotBlank();
            assertThat(f.getAirlineCode()).isNotBlank();
        });
    }

    @Test
    void containsKeyFlights() {
        when(flights.count()).thenReturn(0L);

        new KnownFlightSeeder(flights).run();

        ArgumentCaptor<KnownFlight> captor = ArgumentCaptor.forClass(KnownFlight.class);
        verify(flights, times(43)).save(captor.capture());
        Set<String> keys = captor.getAllValues().stream()
                .map(f -> f.getCorridor().name() + "|" + f.getCode())
                .collect(Collectors.toSet());

        assertThat(keys).contains(
                "INTERNATIONAL_ARRIVAL|KQ 480",
                "INTERNATIONAL_ARRIVAL|QR 1361",
                "INTERNATIONAL_ARRIVAL|EK 725",
                "ZNZ|PW 714",
                "ZNZ|TC 100",
                "ZNZ|CQ 101");
    }
}
