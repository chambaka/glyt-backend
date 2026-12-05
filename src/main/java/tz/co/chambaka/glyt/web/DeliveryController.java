package tz.co.chambaka.glyt.web;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import tz.co.chambaka.glyt.service.DeliveryAssignmentService;
import tz.co.chambaka.glyt.service.DeliveryAssignmentService.View;
import tz.co.chambaka.glyt.web.dto.GlytDtos.*;

@RestController
@RequestMapping("/api/v1/deliveries")
@RequiredArgsConstructor
public class DeliveryController {
    private final DeliveryAssignmentService deliveries;

    @PostMapping("/assign")
    public View assign(@RequestBody AssignDeliveryRequest request) { return deliveries.assign(request); }
    @GetMapping("/drivers")
    public List<DeliveryAssignmentService.DriverOption> drivers() { return deliveries.drivers(); }
    @GetMapping("/mine")
    public List<View> mine() { return deliveries.mine(); }
    @PostMapping("/{id}/start-transit")
    public View start(@PathVariable Long id, @RequestBody LocationFix fix) { return deliveries.start(id, fix); }
    @PostMapping("/{id}/complete")
    public View complete(@PathVariable Long id, @RequestBody DeliverHotelRequest request) { return deliveries.complete(id, request); }
    @PostMapping("/{id}/fail")
    public View fail(@PathVariable Long id, @RequestBody FailDeliveryRequest request) { return deliveries.fail(id, request); }
    @PostMapping("/{id}/photo")
    public PhotoView photo(@PathVariable Long id, @RequestPart("file") MultipartFile file) { return deliveries.photo(id, file); }
}
