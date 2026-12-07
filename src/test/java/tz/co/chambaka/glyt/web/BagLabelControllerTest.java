package tz.co.chambaka.glyt.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import tz.co.chambaka.glyt.service.BagLabelService;
import tz.co.chambaka.glyt.web.dto.GlytDtos.AllocateBagLabelsRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.BagLabelBatchView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.BagLabelView;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BagLabelControllerTest {

    @Mock BagLabelService labels;
    @InjectMocks BagLabelController controller;

    @Test
    void allocateDelegates() {
        AllocateBagLabelsRequest request = new AllocateBagLabelsRequest(10);
        BagLabelBatchView batch = mock(BagLabelBatchView.class);
        when(labels.allocate(request)).thenReturn(batch);
        assertThat(controller.allocate(request)).isSameAs(batch);
    }

    @Test
    void listDelegates() {
        List<BagLabelView> rows = List.of();
        when(labels.list("UNUSED", "b1")).thenReturn(rows);
        assertThat(controller.list("UNUSED", "b1")).isSameAs(rows);
    }

    @Test
    void qrReturnsPng() {
        when(labels.png("BG-1")).thenReturn(new byte[]{1, 2});
        ResponseEntity<byte[]> response = controller.qr("BG-1");
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).containsExactly(1, 2);
    }

    @Test
    void downloadReturnsAttachment() {
        when(labels.zipBatch("batch")).thenReturn(new byte[]{9});
        ResponseEntity<byte[]> response = controller.download("batch");
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getFirst("Content-Disposition")).contains("bag-labels-batch.zip");
        assertThat(response.getBody()).containsExactly(9);
    }

    @Test
    void voidDelegates() {
        BagLabelView view = mock(BagLabelView.class);
        when(labels.voidLabel("BG-1")).thenReturn(view);
        assertThat(controller.voidLabel("BG-1")).isSameAs(view);
        verify(labels).voidLabel("BG-1");
    }
}
