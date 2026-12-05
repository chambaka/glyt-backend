package tz.co.chambaka.glyt.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;
import tz.co.chambaka.glyt.service.PhotoService;
import tz.co.chambaka.glyt.service.ShipmentService;
import tz.co.chambaka.glyt.web.dto.GlytDtos.CreateShipmentRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.ShipmentDocumentView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.ShipmentView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.UpdateShipmentSettlementRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ShipmentControllerTest {

    @Mock
    ShipmentService shipments;
    @Mock
    ShipmentView view;
    @Mock
    ShipmentDocumentView document;
    @InjectMocks
    ShipmentController controller;

    @Test
    void listDelegates() {
        List<ShipmentView> rows = List.of(view);
        when(shipments.list("OPEN")).thenReturn(rows);
        assertThat(controller.list("OPEN")).isSameAs(rows);
    }

    @Test
    void createDelegates() {
        CreateShipmentRequest request = mock(CreateShipmentRequest.class);
        when(shipments.create(request)).thenReturn(view);
        assertThat(controller.create(request)).isSameAs(view);
    }

    @Test
    void detailDelegates() {
        when(shipments.detail(4L)).thenReturn(view);
        assertThat(controller.detail(4L)).isSameAs(view);
    }

    @Test
    void submitDelegates() {
        when(shipments.submit(4L)).thenReturn(view);
        assertThat(controller.submit(4L)).isSameAs(view);
    }

    @Test
    void uploadDelegates() {
        MultipartFile file = mock(MultipartFile.class);
        when(shipments.uploadDocument(4L, "AWB", file)).thenReturn(document);
        assertThat(controller.upload(4L, "AWB", file)).isSameAs(document);
    }

    @Test
    void updateSettlementDelegates() {
        UpdateShipmentSettlementRequest request = mock(UpdateShipmentSettlementRequest.class);
        when(shipments.updateSettlementDetails(4L, request)).thenReturn(view);
        assertThat(controller.updateSettlement(4L, request)).isSameAs(view);
    }

    @Test
    void paymentCompletedDelegates() {
        when(shipments.markPaymentCompleted(4L)).thenReturn(view);
        assertThat(controller.paymentCompleted(4L)).isSameAs(view);
    }

    @Test
    void downloadSetsContentType() {
        byte[] body = {1, 2, 3};
        when(shipments.loadDocument(8L)).thenReturn(new PhotoService.StoredFile(body, "application/pdf"));
        ResponseEntity<byte[]> response = controller.download(8L);
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PDF);
        assertThat(response.getBody()).isEqualTo(body);
        verify(shipments).loadDocument(8L);
    }
}
