package tz.co.chambaka.glyt.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tz.co.chambaka.glyt.service.CxService;
import tz.co.chambaka.glyt.web.dto.GlytDtos.AmendmentCreateRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.AmendmentDecideRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.AmendmentRequestView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.CaseInteractionRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.CaseInteractionView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.CxSearchHit;
import tz.co.chambaka.glyt.web.dto.GlytDtos.SupportCaseCreateRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.SupportCaseDetail;
import tz.co.chambaka.glyt.web.dto.GlytDtos.SupportCasePatchRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.SupportCaseSummary;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CxControllerTest {

    @Mock
    CxService cx;
    @Mock
    SupportCaseDetail detail;
    @Mock
    SupportCaseSummary summary;
    @Mock
    CaseInteractionView interaction;
    @Mock
    AmendmentRequestView amendment;
    @Mock
    CxSearchHit hit;
    @InjectMocks
    CxController controller;

    @Test
    void casesDelegatesFilter() {
        List<SupportCaseSummary> rows = List.of(summary);
        when(cx.listCases("mine")).thenReturn(rows);
        assertThat(controller.cases("mine")).isSameAs(rows);
    }

    @Test
    void createDelegates() {
        SupportCaseCreateRequest request = mock(SupportCaseCreateRequest.class);
        when(cx.createCase(request)).thenReturn(detail);
        assertThat(controller.create(request)).isSameAs(detail);
    }

    @Test
    void getDelegates() {
        when(cx.getCase(9L)).thenReturn(detail);
        assertThat(controller.get(9L)).isSameAs(detail);
    }

    @Test
    void patchDelegates() {
        SupportCasePatchRequest request = mock(SupportCasePatchRequest.class);
        when(cx.patchCase(9L, request)).thenReturn(detail);
        assertThat(controller.patch(9L, request)).isSameAs(detail);
    }

    @Test
    void interactionDelegates() {
        CaseInteractionRequest request = mock(CaseInteractionRequest.class);
        when(cx.addInteraction(9L, request)).thenReturn(interaction);
        assertThat(controller.interaction(9L, request)).isSameAs(interaction);
    }

    @Test
    void reopenDelegates() {
        when(cx.reopen(9L)).thenReturn(detail);
        assertThat(controller.reopen(9L)).isSameAs(detail);
    }

    @Test
    void searchDelegates() {
        List<CxSearchHit> hits = List.of(hit);
        when(cx.search("q", true)).thenReturn(hits);
        assertThat(controller.search("q", true)).isSameAs(hits);
    }

    @Test
    void amendmentsDelegate() {
        AmendmentCreateRequest create = mock(AmendmentCreateRequest.class);
        when(cx.createAmendment(create)).thenReturn(amendment);
        assertThat(controller.createAmendment(create)).isSameAs(amendment);

        List<AmendmentRequestView> pending = List.of(amendment);
        when(cx.pendingAmendments()).thenReturn(pending);
        assertThat(controller.pendingAmendments("PENDING")).isSameAs(pending);

        AmendmentDecideRequest decide = new AmendmentDecideRequest(true, "ok");
        when(cx.decideAmendment(3L, decide)).thenReturn(amendment);
        assertThat(controller.decide(3L, decide)).isSameAs(amendment);
        verify(cx).decideAmendment(3L, decide);
    }
}
