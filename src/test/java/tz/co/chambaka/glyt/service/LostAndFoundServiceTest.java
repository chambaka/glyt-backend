package tz.co.chambaka.glyt.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import tz.co.chambaka.glyt.config.AppProperties;
import tz.co.chambaka.glyt.domain.Bag;
import tz.co.chambaka.glyt.domain.Booking;
import tz.co.chambaka.glyt.domain.CaseBag;
import tz.co.chambaka.glyt.domain.Customer;
import tz.co.chambaka.glyt.domain.SupportCase;
import tz.co.chambaka.glyt.domain.UserAccount;
import tz.co.chambaka.glyt.domain.enums.OpsEnums.Priority;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.BagRepository;
import tz.co.chambaka.glyt.repo.BookingRepository;
import tz.co.chambaka.glyt.repo.CaseBagRepository;
import tz.co.chambaka.glyt.repo.SupportCaseRepository;
import tz.co.chambaka.glyt.repo.UserAccountRepository;
import tz.co.chambaka.glyt.support.ServiceTestData;
import tz.co.chambaka.glyt.support.TestFixtures;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.LostAndFoundRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.LostAndFoundResponse;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LostAndFoundServiceTest {

    @Mock SupportCaseRepository cases;
    @Mock CaseBagRepository caseBags;
    @Mock BagRepository bags;
    @Mock BookingRepository bookings;
    @Mock UserAccountRepository users;
    @Mock CodeGenerator codes;
    @Mock NotificationService notifications;
    @Mock CustomerAuthService customerAuth;

    private LostAndFoundService service;
    private Customer customer;

    @BeforeEach
    void setUp() {
        AppProperties props = TestFixtures.appProperties();
        service = new LostAndFoundService(
                cases, caseBags, bags, bookings, users, codes, notifications, customerAuth, props, new ObjectMapper()
        );
        customer = ServiceTestData.customer(1L);
        when(codes.next("case", "CX-", 6)).thenReturn("CX-000042");
        when(cases.save(any(SupportCase.class))).thenAnswer(inv -> inv.getArgument(0));
        when(users.findByRoleAndActiveTrueOrderByFullName(Role.CX_OFFICER)).thenReturn(List.of(cxUser("cx@golyt.test")));
        when(users.findByRoleAndActiveTrueOrderByFullName(Role.ADMIN)).thenReturn(List.of());
    }

    @Test
    void golytPathMatchesBagAndNotifies() {
        Bag bag = bag("BG-0001");
        when(bags.findByCodeIgnoreCase("BG-0001")).thenReturn(Optional.of(bag));

        LostAndFoundResponse response = service.submit(golytRequest("BG-0001", null), "127.0.0.1");

        assertThat(response.caseNumber()).isEqualTo("CX-000042");
        ArgumentCaptor<SupportCase> caseCaptor = ArgumentCaptor.forClass(SupportCase.class);
        verify(cases).save(caseCaptor.capture());
        SupportCase saved = caseCaptor.getValue();
        assertThat(saved.getCategory()).isEqualTo("LOST_AND_FOUND");
        assertThat(saved.getPriority()).isEqualTo(Priority.HIGH);
        assertThat(saved.getCustomer()).isEqualTo(customer);
        assertThat(saved.getDescription()).contains("matched").contains("Blue hard-shell");
        verify(caseBags).save(any(CaseBag.class));
        verify(notifications).enqueue(eq("EMAIL"), eq("cx@golyt.test"), eq("LOST_AND_FOUND_SUBMITTED"), any());
        verify(notifications).enqueue(eq("SMS"), eq("+255 777 000 111"), eq("LOST_AND_FOUND_SUBMITTED"), any());
    }

    @Test
    void nonGolytPathCreatesNormalPriorityCase() {
        LostAndFoundResponse response = service.submit(nonGolytRequest(), "10.0.0.1");

        assertThat(response.caseNumber()).isEqualTo("CX-000042");
        ArgumentCaptor<SupportCase> caseCaptor = ArgumentCaptor.forClass(SupportCase.class);
        verify(cases).save(caseCaptor.capture());
        SupportCase saved = caseCaptor.getValue();
        assertThat(saved.getPriority()).isEqualTo(Priority.NORMAL);
        assertThat(saved.getDescription()).contains("NON_GOLYT").contains("KQ 480").contains("Park Hyatt");
        verify(caseBags, never()).save(any());
        verify(bags, never()).findByCodeIgnoreCase(any());
    }

    @Test
    void rejectsMissingConsent() {
        LostAndFoundRequest request = new LostAndFoundRequest(
                "GOLYT", "Ada Lovelace", "+255700000001", "ada@example.com", "KIA",
                "Blue hard-shell", null, null, false, null, null, null, null, null, null, null
        );
        assertThatThrownBy(() -> service.submit(request, "1.1.1.1"))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.status()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void rejectsHoneypot() {
        LostAndFoundRequest request = new LostAndFoundRequest(
                "GOLYT", "Ada Lovelace", "+255700000001", "ada@example.com", "KIA",
                "Blue hard-shell", null, null, true, "http://spam.example", null, null, null, null, null, null
        );
        assertThatThrownBy(() -> service.submit(request, "1.1.1.1"))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.status()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void rejectsInvalidEmail() {
        LostAndFoundRequest request = new LostAndFoundRequest(
                "NON_GOLYT", "Ada Lovelace", "+255700000001", "not-an-email", "hotel",
                "Black duffel", null, null, true, null, null, null, null, "KQ 480", "2026-12-01", "Park Hyatt"
        );
        assertThatThrownBy(() -> service.submit(request, "1.1.1.1"))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.status()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void nonGolytRequiresFlight() {
        LostAndFoundRequest request = new LostAndFoundRequest(
                "NON_GOLYT", "Ada Lovelace", "+255700000001", "ada@example.com", "hotel",
                "Black duffel", null, null, true, null, null, null, null, null, "2026-12-01", "Park Hyatt"
        );
        assertThatThrownBy(() -> service.submit(request, "1.1.1.1"))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.status()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    private LostAndFoundRequest golytRequest(String bagCode, String bookingNumber) {
        return new LostAndFoundRequest(
                "GOLYT", "Ada Lovelace", "+255700000001", "ada@example.com", "KIA",
                "Blue hard-shell with red ribbon", null, "Seen near check-in", true, null,
                bagCode, bookingNumber, "2026-12-01", null, null, null
        );
    }

    private LostAndFoundRequest nonGolytRequest() {
        return new LostAndFoundRequest(
                "NON_GOLYT", "Ada Lovelace", "+255700000001", "ada@example.com", "ZNZ",
                "Black duffel", "Photo on phone", "No GoLyt label", true, null,
                null, null, null, "KQ 480", "2026-12-01", "Park Hyatt"
        );
    }

    private Bag bag(String code) {
        Booking booking = new Booking();
        booking.setId(9L);
        booking.setBookingNumber("BK-9");
        booking.setCustomer(customer);
        Bag bag = new Bag();
        bag.setId(3L);
        bag.setCode(code);
        bag.setCustomer(customer);
        bag.setBooking(booking);
        return bag;
    }

    private static UserAccount cxUser(String email) {
        UserAccount user = new UserAccount();
        user.setId(44L);
        user.setEmail(email);
        user.setRole(Role.CX_OFFICER);
        user.setActive(true);
        return user;
    }
}
