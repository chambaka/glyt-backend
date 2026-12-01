package tz.co.chambaka.glyt.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tz.co.chambaka.glyt.service.PartnerService;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerAssignRateRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerCreateRequest;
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

    @PostMapping("/{id}/assign-rate")
    public PartnerView assignRate(@PathVariable Long id, @RequestBody PartnerAssignRateRequest request) {
        return partners.assignRate(id, request);
    }
}
