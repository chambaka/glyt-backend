package tz.co.chambaka.glyt.bootstrap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import tz.co.chambaka.glyt.domain.Partner;
import tz.co.chambaka.glyt.domain.enums.PartnerStatus;
import tz.co.chambaka.glyt.repo.PartnerRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PartnerSeederTest {

    @Mock
    PartnerRepository partners;
    @Mock
    PasswordEncoder passwords;

    @Test
    void skipsWhenPartnersAlreadyExist() throws Exception {
        when(partners.count()).thenReturn(1L);
        new PartnerSeeder(partners, passwords).run();
        verify(partners, never()).save(any());
    }

    @Test
    void seedsDemoPartnerWhenEmpty() throws Exception {
        when(partners.count()).thenReturn(0L);
        when(passwords.encode("Golyt#2026")).thenReturn("HASH");

        new PartnerSeeder(partners, passwords).run();

        ArgumentCaptor<Partner> saved = ArgumentCaptor.forClass(Partner.class);
        verify(partners).save(saved.capture());
        Partner partner = saved.getValue();
        assertThat(partner.getEmail()).isEqualTo("partner@golyt.co.tz");
        assertThat(partner.getStatus()).isEqualTo(PartnerStatus.APPROVED);
        assertThat(partner.getReferralCode()).isEqualTo("GOLYT-REF");
        assertThat(partner.getWholesaleRateMinor()).isEqualTo(7000L);
        assertThat(partner.getPasswordHash()).isEqualTo("HASH");
        assertThat(partner.isActive()).isTrue();
    }
}
