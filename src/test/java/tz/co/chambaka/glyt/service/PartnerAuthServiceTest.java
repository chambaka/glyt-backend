package tz.co.chambaka.glyt.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import tz.co.chambaka.glyt.config.AppProperties;
import tz.co.chambaka.glyt.domain.Partner;
import tz.co.chambaka.glyt.domain.PartnerPasswordResetToken;
import tz.co.chambaka.glyt.domain.PartnerUser;
import tz.co.chambaka.glyt.domain.enums.PartnerStatus;
import tz.co.chambaka.glyt.repo.PartnerPasswordResetTokenRepository;
import tz.co.chambaka.glyt.repo.PartnerRepository;
import tz.co.chambaka.glyt.repo.PartnerUserRepository;
import tz.co.chambaka.glyt.security.JwtService;
import tz.co.chambaka.glyt.support.TestFixtures;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.MessageResponse;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerAuthResponse;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PartnerAuthServiceTest {

    private static final String GOOD_PASSWORD = "Secure#Pass99";

    @Mock PartnerRepository partners;
    @Mock PartnerUserRepository partnerUsers;
    @Mock PartnerPasswordResetTokenRepository resetTokens;
    @Mock PasswordEncoder passwords;
    @Mock NotificationService notifications;

    private PartnerAuthService auth;
    private Partner partner;
    private AppProperties properties;

    @BeforeEach
    void setUp() {
        properties = TestFixtures.appProperties();
        auth = new PartnerAuthService(
                partners, partnerUsers, resetTokens, passwords, new JwtService(properties), properties, notifications);
        partner = new Partner();
        partner.setId(9L);
        partner.setEmail("partner@golyt.co.tz");
        partner.setLegalName("Demo Partner \"Ltd\"");
        partner.setPasswordHash("ENCODED");
        partner.setActive(true);
        partner.setStatus(PartnerStatus.APPROVED);
        partner.setTokenVersion(1);
        partner.setReferralCode("GOLYT-REF");
        when(passwords.matches(GOOD_PASSWORD, "ENCODED")).thenReturn(true);
        when(passwords.encode(anyString())).thenReturn("NEW-HASH");
    }

    @Test
    void loginViaPartnerUserAccount() {
        PartnerUser user = new PartnerUser();
        user.setActive(true);
        user.setPartner(partner);
        user.setPasswordHash("ENCODED");
        when(partnerUsers.findByEmailIgnoreCase("user@partner.co.tz")).thenReturn(Optional.of(user));

        PartnerAuthResponse response = auth.login("user@partner.co.tz", GOOD_PASSWORD);
        assertThat(response.token()).isNotBlank();
        assertThat(response.partner().email()).isEqualTo("partner@golyt.co.tz");
    }

    @Test
    void loginRejectsDisabledPartnerUser() {
        PartnerUser user = new PartnerUser();
        user.setActive(false);
        user.setPartner(partner);
        when(partnerUsers.findByEmailIgnoreCase("user@partner.co.tz")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> auth.login("user@partner.co.tz", GOOD_PASSWORD))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).status())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void forgotIssuesResetCodeWhenExposeEnabled() {
        when(partners.findByEmailIgnoreCase("partner@golyt.co.tz")).thenReturn(Optional.of(partner));
        when(resetTokens.save(any(PartnerPasswordResetToken.class))).thenAnswer(inv -> inv.getArgument(0));

        MessageResponse response = auth.forgot("partner@golyt.co.tz");

        assertThat(response.message()).contains("password reset code");
        assertThat(response.resetToken()).isNotBlank();
        verify(resetTokens).deleteByPartnerId(9L);
        verify(notifications).enqueue(eq("EMAIL"), eq("partner@golyt.co.tz"), eq("PASSWORD_RESET"), anyString());
    }

    @Test
    void forgotHidesTokenWhenExposeDisabled() {
        AppProperties hidden = withExposeResetToken(false);
        auth = new PartnerAuthService(
                partners, partnerUsers, resetTokens, passwords, new JwtService(hidden), hidden, notifications);
        when(partners.findByEmailIgnoreCase("partner@golyt.co.tz")).thenReturn(Optional.of(partner));
        when(resetTokens.save(any())).thenAnswer(inv -> inv.getArgument(0));

        MessageResponse response = auth.forgot("partner@golyt.co.tz");
        assertThat(response.resetToken()).isNull();
    }

    @Test
    void forgotIsGenericForUnknownEmail() {
        when(partners.findByEmailIgnoreCase("missing@x.com")).thenReturn(Optional.empty());
        MessageResponse response = auth.forgot("missing@x.com");
        assertThat(response.message()).contains("If that email is registered");
        verify(notifications, never()).enqueue(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void resetUpdatesPasswordAndNotifies() {
        PartnerPasswordResetToken stored = new PartnerPasswordResetToken();
        stored.setPartner(partner);
        stored.setExpiresAt(Instant.now().plus(5, ChronoUnit.MINUTES));
        when(resetTokens.findByTokenHash(anyString())).thenReturn(Optional.of(stored));

        MessageResponse response = auth.reset("AB12C", GOOD_PASSWORD);

        assertThat(response.message()).contains("Password updated");
        assertThat(partner.getPasswordHash()).isEqualTo("NEW-HASH");
        assertThat(partner.getTokenVersion()).isEqualTo(2);
        assertThat(stored.getUsedAt()).isNotNull();
        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(notifications).enqueue(eq("EMAIL"), eq("partner@golyt.co.tz"), eq("PASSWORD_CHANGED"), payload.capture());
        assertThat(payload.getValue()).contains("Demo Partner \\\"Ltd\\\"");
    }

    @Test
    void resetRejectsUnknownExpiredOrUsedCodes() {
        when(resetTokens.findByTokenHash(anyString())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> auth.reset("NOPE", GOOD_PASSWORD)).isInstanceOf(ApiException.class);

        PartnerPasswordResetToken expired = new PartnerPasswordResetToken();
        expired.setPartner(partner);
        expired.setExpiresAt(Instant.now().minusSeconds(1));
        when(resetTokens.findByTokenHash(anyString())).thenReturn(Optional.of(expired));
        assertThatThrownBy(() -> auth.reset("AB12C", GOOD_PASSWORD)).isInstanceOf(ApiException.class);

        PartnerPasswordResetToken used = new PartnerPasswordResetToken();
        used.setPartner(partner);
        used.setExpiresAt(Instant.now().plusSeconds(60));
        used.setUsedAt(Instant.now());
        when(resetTokens.findByTokenHash(anyString())).thenReturn(Optional.of(used));
        assertThatThrownBy(() -> auth.reset("AB12C", GOOD_PASSWORD)).isInstanceOf(ApiException.class);
    }

    @Test
    void notifyPasswordChangedUsesGenericHintWithoutPickupPhone() {
        AppProperties noDesk = withPickupPhone("");
        auth = new PartnerAuthService(
                partners, partnerUsers, resetTokens, passwords, new JwtService(noDesk), noDesk, notifications);
        PartnerPasswordResetToken stored = new PartnerPasswordResetToken();
        stored.setPartner(partner);
        stored.setExpiresAt(Instant.now().plusSeconds(60));
        when(resetTokens.findByTokenHash(anyString())).thenReturn(Optional.of(stored));

        auth.reset("AB12C", GOOD_PASSWORD);

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(notifications).enqueue(eq("EMAIL"), eq("partner@golyt.co.tz"), eq("PASSWORD_CHANGED"), payload.capture());
        assertThat(payload.getValue()).contains("contact GoLyt support");
    }

    private AppProperties withExposeResetToken(boolean expose) {
        AppProperties base = TestFixtures.appProperties();
        return new AppProperties(
                base.jwt(),
                base.cors(),
                base.storage(),
                base.ops(),
                base.seed(),
                new AppProperties.Mail(expose),
                base.payments()
        );
    }

    private AppProperties withPickupPhone(String phone) {
        AppProperties base = TestFixtures.appProperties();
        AppProperties.Ops ops = base.ops();
        return new AppProperties(
                base.jwt(),
                base.cors(),
                base.storage(),
                new AppProperties.Ops(
                        ops.overweightKg(),
                        ops.uncollectedDays(),
                        ops.publicBaseUrl(),
                        ops.pickupName(),
                        ops.pickupPlace(),
                        ops.pickupHours(),
                        phone,
                        ops.pickupWhatsapp()
                ),
                base.seed(),
                base.mail(),
                base.payments()
        );
    }
}
