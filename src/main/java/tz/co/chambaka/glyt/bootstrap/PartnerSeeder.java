package tz.co.chambaka.glyt.bootstrap;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import tz.co.chambaka.glyt.config.AppProperties;
import tz.co.chambaka.glyt.domain.Partner;
import tz.co.chambaka.glyt.domain.PartnerUser;
import tz.co.chambaka.glyt.domain.enums.PartnerLicenceStatus;
import tz.co.chambaka.glyt.domain.enums.PartnerStatus;
import tz.co.chambaka.glyt.domain.enums.PartnerUserRole;
import tz.co.chambaka.glyt.repo.PartnerRepository;
import tz.co.chambaka.glyt.repo.PartnerUserRepository;

@Component
@Order(30)
public class PartnerSeeder implements CommandLineRunner {

    private static final long BRD_PARTNER_RATE = 7565L;
    private static final String DEMO_PASSWORD = "Golyt#2026";

    private final AppProperties properties;
    private final PartnerRepository partners;
    private final PartnerUserRepository partnerUsers;
    private final PasswordEncoder passwords;

    public PartnerSeeder(
            AppProperties properties,
            PartnerRepository partners,
            PartnerUserRepository partnerUsers,
            PasswordEncoder passwords
    ) {
        this.properties = properties;
        this.partners = partners;
        this.partnerUsers = partnerUsers;
        this.passwords = passwords;
    }

    @Override
    public void run(String... args) {
        if (!properties.seed().enabled()) {
            return;
        }
        Partner demo = ensurePartner(
                "partner@golyt.co.tz",
                "GoLyt Demo Partner Ltd",
                "TZ",
                "Partner Desk",
                "+255700000010",
                "Demo Business Partner for local development.",
                "GOLYT-REF",
                null
        );
        ensureAdminUser(demo);

        Partner chamaeleon = ensurePartner(
                "ops@chamaeleon-reisen.de",
                "Chamaeleon Reisen",
                "DE",
                "Chamaeleon Desk",
                "+4915123456789",
                "Initial pilot Business Partner (BRD V3 / Chamaeleon Reisen).",
                "CHAMAELEON",
                "#F5C518"
        );
        ensureAdminUser(chamaeleon);
    }

    private Partner ensurePartner(
            String email,
            String legalName,
            String country,
            String contact,
            String phone,
            String details,
            String referral,
            String brandPrimary
    ) {
        return partners.findByEmailIgnoreCase(email).orElseGet(() -> {
            Partner partner = new Partner();
            partner.setLegalName(legalName);
            partner.setDisplayName(legalName);
            partner.setBrandPrimary(brandPrimary);
            partner.setCountry(country);
            partner.setContactPerson(contact);
            partner.setEmail(email);
            partner.setPhone(phone);
            partner.setRegistrationDetails(details);
            partner.setStatus(PartnerStatus.ACTIVATED);
            partner.setLicenceStatus(PartnerLicenceStatus.APPROVED);
            partner.setReferralCode(referral);
            partner.setWholesaleRateMinor(BRD_PARTNER_RATE);
            partner.setCurrency("USD");
            partner.setPasswordHash(passwords.encode(DEMO_PASSWORD));
            partner.setActive(true);
            return partners.save(partner);
        });
    }

    private void ensureAdminUser(Partner partner) {
        if (partnerUsers.existsByEmailIgnoreCase(partner.getEmail())) {
            return;
        }
        PartnerUser user = new PartnerUser();
        user.setPartner(partner);
        user.setEmail(partner.getEmail());
        user.setFullName(partner.getContactPerson());
        user.setPasswordHash(passwords.encode(DEMO_PASSWORD));
        user.setRole(PartnerUserRole.ADMIN);
        user.setActive(true);
        partnerUsers.save(user);
    }
}
