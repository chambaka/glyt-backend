package tz.co.chambaka.glyt.bootstrap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import tz.co.chambaka.glyt.config.AppProperties;
import tz.co.chambaka.glyt.domain.Partner;
import tz.co.chambaka.glyt.domain.PartnerUser;
import tz.co.chambaka.glyt.domain.enums.PartnerStatus;
import tz.co.chambaka.glyt.domain.enums.PartnerUserRole;
import tz.co.chambaka.glyt.repo.PartnerRepository;
import tz.co.chambaka.glyt.repo.PartnerUserRepository;
import tz.co.chambaka.glyt.support.TestFixtures;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PartnerSeederTest {

    @Mock
    PartnerRepository partners;
    @Mock
    PartnerUserRepository partnerUsers;
    @Mock
    PasswordEncoder passwords;

    private static AppProperties props(boolean seedEnabled) {
        var base = TestFixtures.appProperties();
        return new AppProperties(
                base.jwt(),
                base.cors(),
                base.storage(),
                base.ops(),
                new AppProperties.Seed(seedEnabled),
                base.mail(),
                base.payments(),
                base.geofence()
        );
    }

    @Test
    void skipsWhenSeedDisabled() throws Exception {
        new PartnerSeeder(props(false), partners, partnerUsers, passwords).run();

        verify(partners, never()).findByEmailIgnoreCase(anyString());
        verify(partners, never()).save(any());
        verify(partnerUsers, never()).save(any());
    }

    @Test
    void skipsPartnerSaveWhenEmailsAlreadyExistButStillSeedsUsers() throws Exception {
        Partner existing = new Partner();
        existing.setId(1L);
        existing.setEmail("partner@golyt.co.tz");
        existing.setContactPerson("Partner Desk");
        when(partners.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(existing));
        when(partnerUsers.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(passwords.encode("Golyt#2026")).thenReturn("HASH");
        when(partnerUsers.save(any(PartnerUser.class))).thenAnswer(invocation -> invocation.getArgument(0));

        new PartnerSeeder(props(true), partners, partnerUsers, passwords).run();

        verify(partners, never()).save(any());
        verify(partnerUsers, times(2)).save(any(PartnerUser.class));
    }

    @Test
    void seedsDemoAndChamaeleonWhenMissing() throws Exception {
        when(partners.findByEmailIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(passwords.encode("Golyt#2026")).thenReturn("HASH");
        when(partners.save(any(Partner.class))).thenAnswer(invocation -> {
            Partner row = invocation.getArgument(0);
            if (row.getId() == null) {
                row.setId(row.getEmail().contains("chamaeleon") ? 2L : 1L);
            }
            return row;
        });
        when(partnerUsers.existsByEmailIgnoreCase(anyString())).thenReturn(false);
        when(partnerUsers.save(any(PartnerUser.class))).thenAnswer(invocation -> invocation.getArgument(0));

        new PartnerSeeder(props(true), partners, partnerUsers, passwords).run();

        ArgumentCaptor<Partner> saved = ArgumentCaptor.forClass(Partner.class);
        verify(partners, times(2)).save(saved.capture());
        List<Partner> rows = saved.getAllValues();
        assertThat(rows).extracting(Partner::getEmail)
                .containsExactlyInAnyOrder("partner@golyt.co.tz", "ops@chamaeleon-reisen.de");
        Partner demo = rows.stream().filter(p -> p.getEmail().startsWith("partner@")).findFirst().orElseThrow();
        assertThat(demo.getStatus()).isEqualTo(PartnerStatus.ACTIVATED);
        assertThat(demo.getReferralCode()).isEqualTo("GOLYT-REF");
        assertThat(demo.getWholesaleRateMinor()).isEqualTo(7565L);
        assertThat(demo.getPasswordHash()).isEqualTo("HASH");
        Partner chamaeleon = rows.stream().filter(p -> p.getEmail().contains("chamaeleon")).findFirst().orElseThrow();
        assertThat(chamaeleon.getLegalName()).isEqualTo("Chamaeleon Reisen");
        assertThat(chamaeleon.getReferralCode()).isEqualTo("CHAMAELEON");

        ArgumentCaptor<PartnerUser> users = ArgumentCaptor.forClass(PartnerUser.class);
        verify(partnerUsers, times(2)).save(users.capture());
        assertThat(users.getAllValues()).allMatch(u -> u.getRole() == PartnerUserRole.ADMIN);
        assertThat(users.getAllValues()).extracting(PartnerUser::getEmail)
                .containsExactlyInAnyOrder("partner@golyt.co.tz", "ops@chamaeleon-reisen.de");
    }
}
