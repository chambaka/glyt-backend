package tz.co.chambaka.glyt.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tz.co.chambaka.glyt.domain.Partner;
import tz.co.chambaka.glyt.domain.enums.PartnerStatus;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.PartnerRepository;
import tz.co.chambaka.glyt.security.AuthUser;
import tz.co.chambaka.glyt.security.CurrentUser;
import tz.co.chambaka.glyt.security.JwtService;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerAuthResponse;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerView;

@Service
public class PartnerAuthService {

    private final PartnerRepository partners;
    private final PasswordEncoder passwords;
    private final JwtService jwt;

    public PartnerAuthService(PartnerRepository partners, PasswordEncoder passwords, JwtService jwt) {
        this.partners = partners;
        this.passwords = passwords;
        this.jwt = jwt;
    }

    @Transactional
    public PartnerAuthResponse login(String email, String password) {
        Partner partner = partners.findByEmailIgnoreCase(email == null ? "" : email.trim())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Email or password is not correct."));
        if (!partner.isActive() || partner.getStatus() == PartnerStatus.DISABLED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This partner account is disabled.");
        }
        if (partner.getStatus() != PartnerStatus.APPROVED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This partner account is awaiting approval.");
        }
        if (!passwords.matches(password == null ? "" : password, partner.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Email or password is not correct.");
        }
        return issue(partner);
    }

    @Transactional(readOnly = true)
    public PartnerView me() {
        return PartnerService.toView(requirePartner());
    }

    public Partner requirePartner() {
        AuthUser principal = CurrentUser.get();
        if (principal.role() != Role.PARTNER) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Partner sign-in is required for this action.");
        }
        Partner partner = partners.findById(principal.id())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Sign in to continue."));
        if (!partner.isActive() || partner.getStatus() != PartnerStatus.APPROVED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This partner account is not active.");
        }
        return partner;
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
}
