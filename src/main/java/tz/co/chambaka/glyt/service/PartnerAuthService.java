package tz.co.chambaka.glyt.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tz.co.chambaka.glyt.config.AppProperties;
import tz.co.chambaka.glyt.domain.Partner;
import tz.co.chambaka.glyt.domain.PartnerPasswordResetToken;
import tz.co.chambaka.glyt.domain.PartnerUser;
import tz.co.chambaka.glyt.domain.enums.PartnerStatus;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.PartnerPasswordResetTokenRepository;
import tz.co.chambaka.glyt.repo.PartnerRepository;
import tz.co.chambaka.glyt.repo.PartnerUserRepository;
import tz.co.chambaka.glyt.security.AuthUser;
import tz.co.chambaka.glyt.security.CurrentUser;
import tz.co.chambaka.glyt.security.JwtService;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.MessageResponse;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerAuthResponse;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerView;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;

@Service
public class PartnerAuthService {

    private static final Logger log = LoggerFactory.getLogger(PartnerAuthService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String OTP_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final String GENERIC =
            "If that email is registered, a password reset code was sent.";

    private final PartnerRepository partners;
    private final PartnerUserRepository partnerUsers;
    private final PartnerPasswordResetTokenRepository resetTokens;
    private final PasswordEncoder passwords;
    private final JwtService jwt;
    private final AppProperties properties;
    private final NotificationService notifications;

    public PartnerAuthService(
            PartnerRepository partners,
            PartnerUserRepository partnerUsers,
            PartnerPasswordResetTokenRepository resetTokens,
            PasswordEncoder passwords,
            JwtService jwt,
            AppProperties properties,
            NotificationService notifications
    ) {
        this.partners = partners;
        this.partnerUsers = partnerUsers;
        this.resetTokens = resetTokens;
        this.passwords = passwords;
        this.jwt = jwt;
        this.properties = properties;
        this.notifications = notifications;
    }

    @Transactional
    public PartnerAuthResponse login(String email, String password) {
        String normalized = email == null ? "" : email.trim();
        String rawPassword = password == null ? "" : password;

        var userOpt = partnerUsers.findByEmailIgnoreCase(normalized);
        if (userOpt.isPresent()) {
            PartnerUser user = userOpt.get();
            if (!user.isActive()) {
                throw new ApiException(HttpStatus.FORBIDDEN, "This partner account is disabled.");
            }
            Partner partner = user.getPartner();
            assertPartnerCanLogin(partner);
            if (!passwords.matches(rawPassword, user.getPasswordHash())) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "Email or password is not correct.");
            }
            return issue(partner);
        }

        Partner partner = partners.findByEmailIgnoreCase(normalized)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Email or password is not correct."));
        assertPartnerCanLogin(partner);
        if (!passwords.matches(rawPassword, partner.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Email or password is not correct.");
        }
        return issue(partner);
    }

    private static void assertPartnerCanLogin(Partner partner) {
        if (!partner.isActive() || partner.getStatus() == PartnerStatus.DISABLED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This partner account is disabled.");
        }
        if (!partner.getStatus().canLogin()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This partner account is awaiting approval.");
        }
    }

    @Transactional
    public MessageResponse forgot(String email) {
        String token = partners.findByEmailIgnoreCase(email == null ? "" : email.trim())
                .filter(Partner::isActive)
                .filter(partner -> partner.getStatus().canLogin())
                .map(this::issueEmailReset)
                .orElse(null);
        return new MessageResponse(GENERIC, properties.mail().exposeResetToken() ? token : null);
    }

    @Transactional
    public MessageResponse reset(String rawToken, String password) {
        PartnerPasswordResetToken stored = resetTokens
                .findByTokenHash(hash(normalizeOtp(Texts.required(rawToken, "Reset code"))))
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "This reset code is not valid."));
        if (stored.getUsedAt() != null || stored.getExpiresAt().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This reset code is not valid.");
        }
        Partner partner = stored.getPartner();
        partner.setPasswordHash(passwords.encode(Texts.password(password, partner.getEmail(), partner.getLegalName())));
        partner.setTokenVersion(partner.getTokenVersion() + 1);
        stored.setUsedAt(Instant.now());
        notifyPasswordChanged(partner);
        return new MessageResponse("Password updated. Sign in with the new password.", null);
    }

    @Transactional(readOnly = true)
    public PartnerView me() {
        return PartnerService.toView(requirePartner());
    }

    /** Login-level access: APPROVED (licence onboarding) or ACTIVATED (full portal). */
    public Partner requirePartner() {
        AuthUser principal = CurrentUser.get();
        if (principal.role() != Role.PARTNER) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Partner sign-in is required for this action.");
        }
        Partner partner = partners.findById(principal.id())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Sign in to continue."));
        if (!partner.isActive() || !partner.getStatus().canLogin()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This partner account is not active.");
        }
        return partner;
    }

    /** Full portal access after business-licence approval. */
    public Partner requireActivatedPartner() {
        Partner partner = requirePartner();
        if (!partner.getStatus().isActivated()) {
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "Upload your business licence and wait for GoLyt activation before using this feature.");
        }
        return partner;
    }

    private String issueEmailReset(Partner partner) {
        resetTokens.deleteByPartnerId(partner.getId());
        String raw = generateOtp(5);
        PartnerPasswordResetToken token = new PartnerPasswordResetToken();
        token.setPartner(partner);
        token.setTokenHash(hash(raw));
        token.setExpiresAt(Instant.now().plus(10, ChronoUnit.MINUTES));
        resetTokens.save(token);

        notifications.enqueue(
                "EMAIL",
                partner.getEmail(),
                "PASSWORD_RESET",
                "{\"code\":\"" + raw + "\",\"name\":\"" + escape(partner.getLegalName()) + "\"}"
        );
        if (properties.mail().exposeResetToken()) {
            log.info("Partner password reset email for {} code={}", partner.getEmail(), raw);
        } else {
            log.info("Partner password reset email for {}", partner.getEmail());
        }
        return raw;
    }

    private void notifyPasswordChanged(Partner partner) {
        String desk = properties.ops().pickupPhone();
        String hint = StringUtils.hasText(desk)
                ? "If you did not do this, contact GoLyt on " + desk + "."
                : "If you did not do this, contact GoLyt support.";
        notifications.enqueue(
                "EMAIL",
                partner.getEmail(),
                "PASSWORD_CHANGED",
                "{\"name\":\"" + escape(partner.getLegalName()) + "\",\"hint\":\"" + escape(hint) + "\"}"
        );
    }

    private static String escape(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private PartnerAuthResponse issue(Partner partner) {
        AuthUser principal = new AuthUser(
                partner.getId(),
                partner.getEmail(),
                partner.getLegalName(),
                Role.PARTNER,
                null,
                partner.getTokenVersion(),
                false
        );
        return new PartnerAuthResponse(jwt.generate(principal), jwt.ttlSeconds(), PartnerService.toView(partner));
    }

    private static String hash(String raw) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes()));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String generateOtp(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(OTP_ALPHABET.charAt(RANDOM.nextInt(OTP_ALPHABET.length())));
        }
        return sb.toString();
    }

    private static String normalizeOtp(String raw) {
        return raw.trim().toUpperCase().replaceAll("[^A-Z0-9]", "");
    }
}
