package tz.co.chambaka.glyt.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import tz.co.chambaka.glyt.domain.enums.FlightCorridor;
import tz.co.chambaka.glyt.service.KnownFlightService;
import tz.co.chambaka.glyt.service.KnownHotelService;
import tz.co.chambaka.glyt.service.KnownTourOperatorService;
import tz.co.chambaka.glyt.service.LostAndFoundService;
import tz.co.chambaka.glyt.service.PublicTrackService;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownFlightView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownHotelView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownTourOperatorView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.LostAndFoundRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.LostAndFoundResponse;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PickupView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PublicTrack;
import tz.co.chambaka.glyt.web.dto.GlytDtos.TimelineStep;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PublicControllerTest {

    @Mock
    PublicTrackService tracking;
    @Mock
    KnownFlightService flights;
    @Mock
    KnownHotelService hotels;
    @Mock
    KnownTourOperatorService tourOperators;
    @Mock
    LostAndFoundService lostAndFound;
    @InjectMocks
    PublicController controller;

    private static PublicTrack track(String code) {
        return new PublicTrack(
                code,
                "In transit to hotel",
                "2026-11-13 09:00",
                List.of(new TimelineStep("Received", true), new TimelineStep("Delivered", false)),
                new PickupView("Hotel <Reef>", "ZNZ & Co", "06:00-22:00", "+255777000111", "255777000111")
        );
    }

    @Test
    void trackApiReturnsTrack() {
        PublicTrack track = track("GL-1");
        when(tracking.track("GL-1", "tok")).thenReturn(track);
        assertThat(controller.track("GL-1", "tok")).isSameAs(track);
    }

    @Test
    void trackApiPropagatesInvalidLink() {
        when(tracking.track("GL-1", "bad")).thenThrow(new ApiException(HttpStatus.NOT_FOUND, "invalid"));
        assertThatThrownBy(() -> controller.track("GL-1", "bad"))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.status()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void pageRendersHtmlWithEscapedValues() {
        when(tracking.track("GL-<1>", "tok")).thenReturn(track("GL-<1>"));
        String html = controller.page("GL-<1>", "tok");
        assertThat(html)
                .contains("<!DOCTYPE html>")
                .contains("GL-&lt;1&gt;")
                .contains("In transit to hotel")
                .contains("Hotel delivery")
                .contains("Hotel &lt;Reef&gt;")
                .contains("ZNZ &amp; Co")
                .contains("tel:+255777000111")
                .contains("<li class=\"done\"><span>✓</span>Received</li>")
                .contains("<li class=\"wait\"><span>○</span>Delivered</li>")
                .doesNotContain("GL-<1>");
    }

    @Test
    void pageHandlesNullFieldsAsEmpty() {
        PublicTrack track = new PublicTrack("GL-2", null, null, List.of(),
                new PickupView(null, null, null, null, null));
        when(tracking.track("GL-2", "tok")).thenReturn(track);
        assertThat(controller.page("GL-2", "tok")).contains("GL-2").contains("<ol></ol>");
    }

    @Test
    void pageRendersMissingForInvalidLink() {
        when(tracking.track("GL-1", "bad")).thenThrow(new ApiException(HttpStatus.NOT_FOUND, "invalid"));
        assertThat(controller.page("GL-1", "bad")).contains("Link not valid");
    }

    @Test
    void flightsListsByCorridor() {
        List<KnownFlightView> rows = List.of(new KnownFlightView(1, "KQ 480", "INTERNATIONAL_ARRIVAL", "NBO→JRO", "KQ", "KQ 480 — NBO→JRO", true, 10));
        when(flights.listPublic(FlightCorridor.INTERNATIONAL_ARRIVAL)).thenReturn(rows);
        assertThat(controller.flights("international_arrival")).isSameAs(rows);
    }

    @Test
    void flightsRejectsBadCorridor() {
        assertThatThrownBy(() -> controller.flights("MOON"))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.status()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void hotelsListsPublicCatalog() {
        List<KnownHotelView> rows = List.of(
                new KnownHotelView(1, "Park Hyatt Zanzibar", "Stone Town", "Park Hyatt Zanzibar — Stone Town", true, 10)
        );
        when(hotels.listPublic()).thenReturn(rows);
        assertThat(controller.hotels()).isSameAs(rows);
    }

    @Test
    void tourOperatorsListsPublicCatalog() {
        List<KnownTourOperatorView> rows = List.of(
                new KnownTourOperatorView(1, "Roy Safaris", "Arusha", "Roy Safaris — Arusha", true, 10)
        );
        when(tourOperators.listPublic()).thenReturn(rows);
        assertThat(controller.tourOperators()).isSameAs(rows);
    }

    @Test
    void lostAndFoundDelegatesToService() {
        LostAndFoundRequest request = new LostAndFoundRequest(
                "GOLYT", "Ada", "+255700000000", "ada@example.com", "KIA", "Blue suitcase",
                null, "Left at desk", true, null, "BG-1", null, "2026-12-01", null, null, null
        );
        LostAndFoundResponse response = new LostAndFoundResponse("CX-000001", "ok");
        when(lostAndFound.submit(any(LostAndFoundRequest.class), isNull())).thenReturn(response);
        assertThat(controller.submitLostAndFound(request, null)).isSameAs(response);
    }
}
