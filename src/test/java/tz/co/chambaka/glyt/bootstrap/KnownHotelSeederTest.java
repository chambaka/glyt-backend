package tz.co.chambaka.glyt.bootstrap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tz.co.chambaka.glyt.domain.KnownHotel;
import tz.co.chambaka.glyt.repo.KnownHotelRepository;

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
class KnownHotelSeederTest {

    @Mock
    KnownHotelRepository hotels;

    @Test
    void skipsWhenHotelsAlreadyExist() {
        when(hotels.count()).thenReturn(1L);

        new KnownHotelSeeder(hotels).run();

        verify(hotels).count();
        verify(hotels, never()).save(any());
        verifyNoMoreInteractions(hotels);
    }

    @Test
    void seedsMajorHotelsWhenEmpty() {
        when(hotels.count()).thenReturn(0L);

        new KnownHotelSeeder(hotels).run();

        ArgumentCaptor<KnownHotel> captor = ArgumentCaptor.forClass(KnownHotel.class);
        verify(hotels, times(39)).save(captor.capture());
        List<KnownHotel> saved = captor.getAllValues();

        assertThat(saved).hasSize(39);
        assertThat(saved).extracting(KnownHotel::getName).doesNotHaveDuplicates();
        assertThat(saved).allSatisfy(h -> {
            assertThat(h.isActive()).isTrue();
            assertThat(h.getName()).isNotBlank();
        });

        Set<String> names = saved.stream().map(KnownHotel::getName).collect(Collectors.toSet());
        assertThat(names).contains(
                "Park Hyatt Zanzibar",
                "Serena Hotel Zanzibar",
                "Zuri Zanzibar",
                "Meliá Zanzibar",
                "Baraza Resort & Spa",
                "Other / not listed"
        );
    }
}
