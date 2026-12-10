package tz.co.chambaka.glyt.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tz.co.chambaka.glyt.service.PartnerService;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerAssignRateRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerCreateRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerView;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PartnerControllerTest {

    @Mock
    PartnerService partners;
    @Mock
    PartnerView view;
    @InjectMocks
    PartnerController controller;

    @Test
    void listDelegates() {
        List<PartnerView> rows = List.of(view);
        when(partners.list()).thenReturn(rows);
        assertThat(controller.list()).isSameAs(rows);
    }

    @Test
    void getDelegates() {
        when(partners.get(9L)).thenReturn(view);
        assertThat(controller.get(9L)).isSameAs(view);
    }

    @Test
    void createDelegates() {
        PartnerCreateRequest request = mock(PartnerCreateRequest.class);
        when(partners.create(request)).thenReturn(view);
        assertThat(controller.create(request)).isSameAs(view);
    }

    @Test
    void approveDelegates() {
        when(partners.approve(9L)).thenReturn(view);
        assertThat(controller.approve(9L)).isSameAs(view);
    }

    @Test
    void disableDelegates() {
        when(partners.disable(9L)).thenReturn(view);
        assertThat(controller.disable(9L)).isSameAs(view);
    }

    @Test
    void deleteDelegates() {
        assertThat(controller.delete(9L).getStatusCode().value()).isEqualTo(204);
        verify(partners).delete(9L);
    }

    @Test
    void assignRateDelegates() {
        PartnerAssignRateRequest request = new PartnerAssignRateRequest(7000L, "USD");
        when(partners.assignRate(9L, request)).thenReturn(view);
        assertThat(controller.assignRate(9L, request)).isSameAs(view);
        verify(partners).assignRate(9L, request);
    }
}
