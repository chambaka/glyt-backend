package tz.co.chambaka.glyt.bootstrap;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import tz.co.chambaka.glyt.domain.Counter;
import tz.co.chambaka.glyt.domain.UserAccount;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.CounterRepository;
import tz.co.chambaka.glyt.repo.UserAccountRepository;

/**
 * Ensures shipment counter and a Finance seed user exist on already-seeded databases.
 */
@Component
@Order(15)
public class ShipmentBootstrap implements CommandLineRunner {

    private final CounterRepository counters;
    private final UserAccountRepository users;
    private final PasswordEncoder passwords;

    public ShipmentBootstrap(CounterRepository counters, UserAccountRepository users, PasswordEncoder passwords) {
        this.counters = counters;
        this.users = users;
        this.passwords = passwords;
    }

    @Override
    public void run(String... args) {
        if (!counters.existsById("shipment")) {
            Counter counter = new Counter();
            counter.setName("shipment");
            counter.setValue(0);
            counters.save(counter);
        }
        if (users.findByEmailIgnoreCase("finance@golyt.co.tz").isEmpty()) {
            UserAccount user = new UserAccount();
            user.setFullName("Neema Finance");
            user.setEmail("finance@golyt.co.tz");
            user.setPhone("+255700000005");
            user.setPasswordHash(passwords.encode("Golyt#2026"));
            user.setRole(Role.FINANCE_OFFICER);
            user.setActive(true);
            user.setMustChangePassword(false);
            users.save(user);
        }
    }
}
