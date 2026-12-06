package tz.co.chambaka.glyt.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tz.co.chambaka.glyt.service.PartnerAuthService;
import tz.co.chambaka.glyt.service.PartnerService;
import tz.co.chambaka.glyt.service.PartnerService.PartnerBookingRequestAdapter;
import tz.co.chambaka.glyt.web.dto.GlytDtos.BookingView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.LoginRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerAuthResponse;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerBookingRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerProfileUpdateRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerRegisterRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerView;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PartnerPortalControllerTest {

    @Mock
    PartnerAuthService auth;
    @Mock
    PartnerService partners;
    @Mock
    PartnerView view;
    @Mock
    BookingView booking;
    @InjectMocks
    PartnerPortalController controller;

    @Test
    void registerDelegates() {
        PartnerRegisterRequest request = mock(PartnerRegisterRequest.class);
        when(partners.register(request)).thenReturn(view);
        assertThat(controller.register(request)).isSameAs(view);
    }

    @Test
    void loginDelegates() {
        PartnerAuthResponse response = mock(PartnerAuthResponse.class);
        when(auth.login("a@b.c", "secret")).thenReturn(response);
        assertThat(controller.login(new LoginRequest("a@b.c", "secret"))).isSameAs(response);
    }

    @Test
    void meDelegates() {
        when(auth.me()).thenReturn(view);
        assertThat(controller.me()).isSameAs(view);
    }

    @Test
    void updateMeDelegates() {
        PartnerProfileUpdateRequest request = new PartnerProfileUpdateRequest(
                "GoLyt Demo", "Fatma", "+255700000000", "#062B4F");
        when(partners.updateProfile(request)).thenReturn(view);
        assertThat(controller.updateMe(request)).isSameAs(view);
    }

    @Test
    void bookingsDelegates() {
        List<BookingView> rows = List.of(booking);
        when(partners.myBookings()).thenReturn(rows);
        assertThat(controller.bookings()).isSameAs(rows);
    }

    @Test
    void createBookingAdaptsRequest() {
        PartnerBookingRequest request = new PartnerBookingRequest(
                "Name", "+2557", "a@b.c", "TZ", "P1", 1, null,
                "KQ 1", "2026-01-01", "2026-01-02", "2026-01-10", null,
                null, null, "Hotel", null, 1, 10.0, "TZ", true, true,
                "INCLUDED", null, null);
        when(partners.createBooking(any(PartnerBookingRequestAdapter.class))).thenReturn(booking);

        assertThat(controller.createBooking(request)).isSameAs(booking);

        ArgumentCaptor<PartnerBookingRequestAdapter> captor = ArgumentCaptor.forClass(PartnerBookingRequestAdapter.class);
        verify(partners).createBooking(captor.capture());
        assertThat(captor.getValue().travellerFullName()).isEqualTo("Name");
        assertThat(captor.getValue().zanzibarHotel()).isEqualTo("Hotel");
    }
}
