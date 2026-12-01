package tz.co.chambaka.glyt.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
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

@RestController
@RequestMapping("/api/v1/cx")
public class CxController {

    private final CxService cx;

    public CxController(CxService cx) {
        this.cx = cx;
    }

    @GetMapping("/cases")
    public List<SupportCaseSummary> cases(@RequestParam(required = false) String filter) {
        return cx.listCases(filter);
    }

    @PostMapping("/cases")
    public SupportCaseDetail create(@RequestBody SupportCaseCreateRequest request) {
        return cx.createCase(request);
    }

    @GetMapping("/cases/{id}")
    public SupportCaseDetail get(@PathVariable Long id) {
        return cx.getCase(id);
    }

    @PatchMapping("/cases/{id}")
    public SupportCaseDetail patch(@PathVariable Long id, @RequestBody SupportCasePatchRequest request) {
        return cx.patchCase(id, request);
    }

    @PostMapping("/cases/{id}/interactions")
    public CaseInteractionView interaction(@PathVariable Long id, @RequestBody CaseInteractionRequest request) {
        return cx.addInteraction(id, request);
    }

    @PostMapping("/cases/{id}/reopen")
    public SupportCaseDetail reopen(@PathVariable Long id) {
        return cx.reopen(id);
    }

    @GetMapping("/search")
    public List<CxSearchHit> search(
            @RequestParam String q,
            @RequestParam(required = false, defaultValue = "false") boolean verified
    ) {
        return cx.search(q, verified);
    }

    @PostMapping("/amendments")
    public AmendmentRequestView createAmendment(@RequestBody AmendmentCreateRequest request) {
        return cx.createAmendment(request);
    }

    @GetMapping("/amendments")
    public List<AmendmentRequestView> pendingAmendments(@RequestParam(required = false) String status) {
        // Pending queue is the default CX inbox; ignore other status filters for now.
        return cx.pendingAmendments();
    }

    @PostMapping("/amendments/{id}/decide")
    public AmendmentRequestView decide(@PathVariable Long id, @RequestBody AmendmentDecideRequest request) {
        return cx.decideAmendment(id, request);
    }
}
