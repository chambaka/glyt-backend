package tz.co.chambaka.glyt.bootstrap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import tz.co.chambaka.glyt.domain.Counter;
import tz.co.chambaka.glyt.domain.UserAccount;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.CounterRepository;
import tz.co.chambaka.glyt.repo.UserAccountRepository;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ShipmentBootstrapTest {

    @Mock
    CounterRepository counters;
    @Mock
    UserAccountRepository users;
    @Mock
    PasswordEncoder passwords;

    @Test
    void createsCounterAndFinanceUserWhenMissing() throws Exception {
        when(counters.existsById("shipment")).thenReturn(false);
        when(users.findByEmailIgnoreCase("finance@golyt.co.tz")).thenReturn(Optional.empty());
        when(passwords.encode("Golyt#2026")).thenReturn("HASH");

        new ShipmentBootstrap(counters, users, passwords).run();

        ArgumentCaptor<Counter> counter = ArgumentCaptor.forClass(Counter.class);
        verify(counters).save(counter.capture());
        assertThat(counter.getValue().getName()).isEqualTo("shipment");
        assertThat(counter.getValue().getValue()).isEqualTo(0);

        ArgumentCaptor<UserAccount> user = ArgumentCaptor.forClass(UserAccount.class);
        verify(users).save(user.capture());
        assertThat(user.getValue().getEmail()).isEqualTo("finance@golyt.co.tz");
        assertThat(user.getValue().getRole()).isEqualTo(Role.FINANCE_OFFICER);
        assertThat(user.getValue().getPasswordHash()).isEqualTo("HASH");
        assertThat(user.getValue().isMustChangePassword()).isFalse();
    }

    @Test
    void skipsExistingCounterAndFinanceUser() throws Exception {
        when(counters.existsById("shipment")).thenReturn(true);
        when(users.findByEmailIgnoreCase("finance@golyt.co.tz")).thenReturn(Optional.of(new UserAccount()));

        new ShipmentBootstrap(counters, users, passwords).run();

        verify(counters, never()).save(any());
        verify(users, never()).save(any());
    }
}
