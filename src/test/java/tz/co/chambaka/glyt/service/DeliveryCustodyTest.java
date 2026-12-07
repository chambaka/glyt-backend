package tz.co.chambaka.glyt.service;

import jakarta.persistence.EntityManager;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tz.co.chambaka.glyt.config.AppProperties;
import tz.co.chambaka.glyt.domain.*;
import tz.co.chambaka.glyt.domain.DeliveryAssignment.Status;
import tz.co.chambaka.glyt.domain.enums.BagStatus;
import tz.co.chambaka.glyt.domain.enums.OpsEnums.*;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.BaggageExceptionRepository;
import tz.co.chambaka.glyt.repo.CustodyEventRepository;
import tz.co.chambaka.glyt.security.AuthUser;
import tz.co.chambaka.glyt.support.ServiceTestData;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.*;
import static org.assertj.core.api.Assertions.*;

@DataJpaTest(showSql = false, properties = {
        "spring.test.database.replace=none",
        "spring.datasource.url=jdbc:h2:mem:custody;MODE=MySQL;NON_KEYWORDS=VALUE;DB_CLOSE_DELAY=-1"})
@org.springframework.test.context.ActiveProfiles("test")
@EnableConfigurationProperties(AppProperties.class)
@Import({DeliveryAssignmentService.class, BagService.class, ExceptionService.class, Journal.class,
        StaffContext.class, GeofenceService.class})
class DeliveryCustodyTest {
    @Autowired EntityManager em;
    @Autowired DeliveryAssignmentService deliveries;
    @Autowired CustodyEventRepository events;
    @Autowired BaggageExceptionRepository exceptions;
    @Autowired GeofenceService geo;
    @MockitoBean BagQueryService queries;
    @MockitoBean NotificationService notifications;
    @MockitoBean CodeGenerator codes;
    @MockitoBean IntakeTopUpService topUps;
    @MockitoBean PhotoService photos;
    @MockitoBean BagLabelService bagLabels;
    Bag bag;
    UserAccount driver;
    UserAccount officer;
    long id;

    @BeforeEach void assign() {
        bag = ServiceTestData.bag(1, BagStatus.RECEIVED_ZNZ);
        bag.setId(null);
        bag.getBooking().setId(null);
        bag.getCustomer().setId(null);
        em.persist(bag.getCustomer());
        em.persist(bag.getBooking());
        em.persist(bag);
        driver = user("driver", Role.DRIVER);
        officer = user("officer", Role.ZNZ_OFFICER);
        login(officer);
        id = deliveries.assign(new AssignDeliveryRequest(bag.getId(), driver.getId(), "Front desk")).id();
    }

    @AfterEach void clearPrincipal() { SecurityContextHolder.clearContext(); }

    @Test void driverCompletesAndJournalsBothLocations() {
        login(driver);
        assertThat(deliveries.mine()).extracting("id").containsExactly(id);
        var pickup = new LocationFix(-6.222, 39.2249, 6., Instant.now(), null);
        assertThat(deliveries.start(id, pickup).status()).isEqualTo(Status.IN_TRANSIT);
        var proof = new Photo();
        proof.setBag(bag);
        proof.setCapturedBy(driver);
        proof.setFilePath("proof.jpg");
        proof.setStage(PhotoStage.HOTEL_DELIVERY);
        em.persist(proof);
        var request = new DeliverHotelRequest("Front Desk", "2026-01-08", true, null,
                -6.16, 39.19, 3., Instant.now(), null);
        assertThat(deliveries.complete(id, request).status()).isEqualTo(Status.DELIVERED);
        em.flush();
        em.clear();
        assertThat(events.findByBagIdOrderByCreatedAtAsc(bag.getId()))
                .extracting(CustodyEvent::getLatitude, CustodyEvent::isLocationValid)
                .containsExactly(tuple(-6.222, true), tuple(-6.16, true));
    }

    @Test void cannotUseAnotherDriversAssignmentThroughEitherRoute() {
        login(user("other", Role.DRIVER));
        assertThat(deliveries.mine()).isEmpty();
        assertThatThrownBy(() -> deliveries.start(id, null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> deliveries.startByBag(bag.getId(), null)).isInstanceOf(ApiException.class);
    }

    @Test void failureWithoutGpsOpensExceptionOnce() {
        login(driver);
        var failed = new FailDeliveryRequest("Hotel closed", null, null, null, null, null);
        assertThat(deliveries.fail(id, failed).status()).isEqualTo(Status.FAILED);
        assertThatThrownBy(() -> deliveries.fail(id, failed)).isInstanceOf(ApiException.class);
        assertThat(exceptions.findByBagIdOrderByCreatedAtDesc(bag.getId()))
                .extracting(BaggageException::getType).containsExactly(ExceptionType.FAILED_HOTEL_DELIVERY);
    }

    @Test void invalidFixesNeedAnExplicitAdminOverride() {
        var outside = new LocationFix(-3.4294, 37.0745, 5., Instant.now(), "Airport desk relocated");
        assertThatThrownBy(() -> geo.validate(outside, geo.znz(), Role.DRIVER)).hasMessageContaining("Outside");
        var override = geo.validate(outside, geo.znz(), Role.ADMIN);
        assertThat(override.valid()).isFalse();
        assertThat(override.note()).contains(outside.overrideReason());
        assertThatThrownBy(() -> geo.validate(null, geo.kia(), Role.ADMIN)).hasMessageContaining("required");
        assertThatThrownBy(() -> geo.validate(new LocationFix(-3.4294, 37.0745, 5.,
                Instant.now().minusSeconds(121), null), geo.kia())).hasMessageContaining("stale");
        assertThatThrownBy(() -> geo.validate(outside, geo.hotel("Missing hotel"))).hasMessageContaining("No geofence");
    }

    private UserAccount user(String name, Role role) {
        var user = new UserAccount();
        user.setFullName(name);
        user.setEmail(name + "@example.test");
        user.setRole(role);
        user.setPasswordHash("unused");
        em.persist(user);
        return user;
    }

    private void login(UserAccount user) {
        var principal = new AuthUser(user.getId(), user.getEmail(), user.getFullName(), user.getRole(), null, 0, false);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null));
    }
}
