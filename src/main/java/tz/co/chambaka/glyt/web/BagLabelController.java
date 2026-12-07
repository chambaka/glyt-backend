package tz.co.chambaka.glyt.web;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tz.co.chambaka.glyt.service.BagLabelService;
import tz.co.chambaka.glyt.web.dto.GlytDtos.AllocateBagLabelsRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.BagLabelBatchView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.BagLabelView;

import java.util.List;

@RestController
@RequestMapping("/api/v1/bag-labels")
public class BagLabelController {

    private final BagLabelService labels;

    public BagLabelController(BagLabelService labels) {
        this.labels = labels;
    }

    @PostMapping("/allocate")
    public BagLabelBatchView allocate(@RequestBody AllocateBagLabelsRequest request) {
        return labels.allocate(request);
    }

    @GetMapping
    public List<BagLabelView> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String batchId
    ) {
        return labels.list(status, batchId);
    }

    @GetMapping("/{code}/qr")
    public ResponseEntity<byte[]> qr(@PathVariable String code) {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(labels.png(code));
    }

    @GetMapping("/batches/{batchId}/download")
    public ResponseEntity<byte[]> download(@PathVariable String batchId) {
        byte[] body = labels.zipBatch(batchId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"bag-labels-" + batchId + ".zip\"")
                // octet-stream avoids some reverse-proxy / WAF rules that block application/zip paths.
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(body);
    }

    @PostMapping("/{code}/void")
    public BagLabelView voidLabel(@PathVariable String code) {
        return labels.voidLabel(code);
    }
}
