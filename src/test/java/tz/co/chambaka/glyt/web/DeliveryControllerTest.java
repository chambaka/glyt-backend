package tz.co.chambaka.glyt.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.multipart.MultipartFile;
import tz.co.chambaka.glyt.service.DeliveryAssignmentService;
import tz.co.chambaka.glyt.service.DeliveryAssignmentService.DriverOption;
import tz.co.chambaka.glyt.service.DeliveryAssignmentService.View;
import tz.co.chambaka.glyt.web.dto.GlytDtos.AssignDeliveryRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.DeliverHotelRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.FailDeliveryRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.LocationFix;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PhotoView;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeliveryControllerTest {

    @Mock DeliveryAssignmentService deliveries;
    @InjectMocks DeliveryController controller;

    @Test
    void delegatesAllEndpoints() {
        AssignDeliveryRequest assign = mock(AssignDeliveryRequest.class);
        View view = mock(View.class);
        when(deliveries.assign(assign)).thenReturn(view);
        assertThat(controller.assign(assign)).isSameAs(view);

        List<DriverOption> drivers = List.of(mock(DriverOption.class));
        when(deliveries.drivers()).thenReturn(drivers);
        assertThat(controller.drivers()).isEqualTo(drivers);

        List<View> mine = List.of(view);
        when(deliveries.mine()).thenReturn(mine);
        assertThat(controller.mine()).isEqualTo(mine);

        LocationFix fix = mock(LocationFix.class);
        when(deliveries.start(3L, fix)).thenReturn(view);
        assertThat(controller.start(3L, fix)).isSameAs(view);

        DeliverHotelRequest complete = mock(DeliverHotelRequest.class);
        when(deliveries.complete(3L, complete)).thenReturn(view);
        assertThat(controller.complete(3L, complete)).isSameAs(view);

        FailDeliveryRequest fail = mock(FailDeliveryRequest.class);
        when(deliveries.fail(3L, fail)).thenReturn(view);
        assertThat(controller.fail(3L, fail)).isSameAs(view);

        MultipartFile file = mock(MultipartFile.class);
        PhotoView photo = mock(PhotoView.class);
        when(deliveries.photo(3L, file)).thenReturn(photo);
        assertThat(controller.photo(3L, file)).isSameAs(photo);

        verify(deliveries).assign(assign);
        verify(deliveries).photo(3L, file);
    }
}
