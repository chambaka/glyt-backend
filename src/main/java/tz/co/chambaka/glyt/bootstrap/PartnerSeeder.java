package tz.co.chambaka.glyt.bootstrap;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import tz.co.chambaka.glyt.domain.Partner;
import tz.co.chambaka.glyt.domain.enums.PartnerStatus;
import tz.co.chambaka.glyt.repo.PartnerRepository;

@Component
@Order(30)
public class PartnerSeeder implements CommandLineRunner {

    private final PartnerRepository partners;
    private final PasswordEncoder passwords;

    public PartnerSeeder(PartnerRepository partners, PasswordEncoder passwords) {
        this.partners = partners;
        this.passwords = passwords;
    }

    @Override
    public void run(String... args) {
        if (partners.count() > 0) {
            return;
        }
        Partner partner = new Partner();
        partner.setLegalName("GoLyt Demo Partner Ltd");
        partner.setCountry("TZ");
        partner.setContactPerson("Partner Desk");
        partner.setEmail("partner@golyt.co.tz");
        partner.setPhone("+255700000010");
        partner.setRegistrationDetails("Demo wholesale partner for local development.");
        partner.setStatus(PartnerStatus.APPROVED);
        partner.setReferralCode("GOLYT-REF");
        partner.setWholesaleRateMinor(7000L);
        partner.setCurrency("USD");
        partner.setPasswordHash(passwords.encode("Golyt#2026"));
        partner.setActive(true);
        partners.save(partner);
    }
}
