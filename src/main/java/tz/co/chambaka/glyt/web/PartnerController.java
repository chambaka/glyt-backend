package tz.co.chambaka.glyt.web;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tz.co.chambaka.glyt.service.PartnerService;
import tz.co.chambaka.glyt.service.PhotoService.StoredFile;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerAssignRateRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerCreateRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerLicenceRejectRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerView;

import java.util.List;

@RestController
@RequestMapping("/api/v1/partners")
public class PartnerController {

    private final PartnerService partners;

    public PartnerController(PartnerService partners) {
        this.partners = partners;
    }

    @GetMapping
    public List<PartnerView> list() {
        return partners.list();
    }

    @GetMapping("/{id}")
    public PartnerView get(@PathVariable Long id) {
        return partners.get(id);
    }

    @PostMapping
    public PartnerView create(@RequestBody PartnerCreateRequest request) {
        return partners.create(request);
    }

    @PostMapping("/{id}/approve")
    public PartnerView approve(@PathVariable Long id) {
        return partners.approve(id);
    }

    @PostMapping("/{id}/disable")
    public PartnerView disable(@PathVariable Long id) {
        return partners.disable(id);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        partners.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/assign-rate")
    public PartnerView assignRate(@PathVariable Long id, @RequestBody PartnerAssignRateRequest request) {
        return partners.assignRate(id, request);
    }

    @PostMapping("/{id}/licence/approve")
    public PartnerView approveLicence(@PathVariable Long id) {
        return partners.approveLicence(id);
    }

    @PostMapping("/{id}/licence/reject")
    public PartnerView rejectLicence(@PathVariable Long id, @RequestBody PartnerLicenceRejectRequest request) {
        return partners.rejectLicence(id, request);
    }

    @GetMapping("/{id}/licence/file")
    public ResponseEntity<byte[]> downloadLicence(@PathVariable Long id) {
        StoredFile file = partners.loadLicenceForAdmin(id);
        PartnerView view = partners.get(id);
        String filename = view.licenceFileName() == null || view.licenceFileName().isBlank()
                ? "licence"
                : view.licenceFileName();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename.replace("\"", "") + "\"")
                .contentType(MediaType.parseMediaType(file.contentType()))
                .body(file.bytes());
    }
}
