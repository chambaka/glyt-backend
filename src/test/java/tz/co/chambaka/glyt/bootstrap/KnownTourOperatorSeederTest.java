package tz.co.chambaka.glyt.bootstrap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tz.co.chambaka.glyt.domain.KnownTourOperator;
import tz.co.chambaka.glyt.repo.KnownTourOperatorRepository;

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
class KnownTourOperatorSeederTest {

    @Mock
    KnownTourOperatorRepository operators;

    @Test
    void skipsWhenOperatorsAlreadyExist() {
        when(operators.count()).thenReturn(1L);

        new KnownTourOperatorSeeder(operators).run();

        verify(operators).count();
        verify(operators, never()).save(any());
        verifyNoMoreInteractions(operators);
    }

    @Test
    void seedsMajorTourOperatorsWhenEmpty() {
        when(operators.count()).thenReturn(0L);

        new KnownTourOperatorSeeder(operators).run();

        ArgumentCaptor<KnownTourOperator> captor = ArgumentCaptor.forClass(KnownTourOperator.class);
        verify(operators, times(65)).save(captor.capture());
        List<KnownTourOperator> saved = captor.getAllValues();

        assertThat(saved).hasSize(65);
        assertThat(saved).extracting(KnownTourOperator::getName).doesNotHaveDuplicates();
        assertThat(saved).allSatisfy(row -> {
            assertThat(row.isActive()).isTrue();
            assertThat(row.getName()).isNotBlank();
        });

        Set<String> names = saved.stream().map(KnownTourOperator::getName).collect(Collectors.toSet());
        assertThat(names).contains(
                "Roy Safaris",
                "Leopard Tours",
                "Safari Makers Ltd",
                "Nile Safaris & Tours",
                "Tanzania Journeys",
                "Not travelling with a tour operator",
                "Other / not listed"
        );
    }
}
