package tz.co.chambaka.glyt.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tz.co.chambaka.glyt.config.AppProperties;
import tz.co.chambaka.glyt.domain.BagLabel;
import tz.co.chambaka.glyt.domain.UserAccount;
import tz.co.chambaka.glyt.domain.enums.BagLabelStatus;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.BagLabelRepository;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.AllocateBagLabelsRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.BagLabelBatchView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.BagLabelView;

import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Service
public class BagLabelService {

    private static final int MIN_ALLOCATE = 1;
    private static final int MAX_ALLOCATE = 500;
    private static final ZoneId OPS_ZONE = ZoneId.of("Africa/Dar_es_Salaam");
    private static final DateTimeFormatter BATCH_DAY = DateTimeFormatter.BASIC_ISO_DATE;
    private static final int BATCH_SEQ_WIDTH = 3;
    private static final int MAX_BATCH_SEQ = 999;

    private final BagLabelRepository labels;
    private final CodeGenerator codes;
    private final StaffContext staff;
    private final QrService qr;
    private final AppProperties properties;

    public BagLabelService(
            BagLabelRepository labels,
            CodeGenerator codes,
            StaffContext staff,
            QrService qr,
            AppProperties properties
    ) {
        this.labels = labels;
        this.codes = codes;
        this.staff = staff;
        this.qr = qr;
        this.properties = properties;
    }

    @Transactional
    public BagLabelBatchView allocate(AllocateBagLabelsRequest request) {
        staff.require(Role.ADMIN);
        UserAccount actor = staff.account();
        int count = request == null || request.count() == null ? 0 : request.count();
        if (count < MIN_ALLOCATE || count > MAX_ALLOCATE) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Allocate between " + MIN_ALLOCATE + " and " + MAX_ALLOCATE + " labels.");
        }
        String batchId = nextBatchId();
        List<BagLabel> created = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            BagLabel label = new BagLabel();
            label.setCode(codes.next("bag", "BG-", 6));
            label.setBatchId(batchId);
            label.setStatus(BagLabelStatus.UNUSED);
            label.setCreatedAt(Instant.now());
            label.setCreatedBy(actor.getId());
            created.add(label);
        }
        labels.saveAll(created);
        return toBatch(batchId, created);
    }

    @Transactional(readOnly = true)
    public List<BagLabelView> list(String status, String batchId) {
        staff.require(Role.ADMIN);
        if (batchId != null && !batchId.isBlank()) {
            if (status != null && !status.isBlank()) {
                return labels.findByBatchIdAndStatusOrderByCodeAsc(batchId.trim(), parseStatus(status))
                        .stream().map(this::toView).toList();
            }
            return labels.findByBatchIdOrderByCodeAsc(batchId.trim()).stream().map(this::toView).toList();
        }
        if (status != null && !status.isBlank()) {
            return labels.findByStatusOrderByCreatedAtDescCodeAsc(parseStatus(status))
                    .stream().map(this::toView).toList();
        }
        return labels.findTop100ByOrderByCreatedAtDesc().stream().map(this::toView).toList();
    }

    @Transactional(readOnly = true)
    public byte[] png(String code) {
        staff.require(Role.ADMIN, Role.KIA_OFFICER);
        BagLabel label = labels.findByCodeIgnoreCase(Texts.required(code, "Label code"))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Bag label was not found."));
        return renderLabel(label.getCode());
    }

    @Transactional(readOnly = true)
    public byte[] zipBatch(String batchId) {
        staff.require(Role.ADMIN);
        List<BagLabel> batch = labels.findByBatchIdOrderByCodeAsc(Texts.required(batchId, "Batch id"));
        if (batch.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Label batch was not found.");
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
                for (BagLabel label : batch) {
                    zip.putNextEntry(new ZipEntry(label.getCode() + ".png"));
                    zip.write(renderLabel(label.getCode()));
                    zip.closeEntry();
                }
            }
            return bytes.toByteArray();
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "The label ZIP could not be created.");
        }
    }

    String publicLostAndFoundUrl(String bagCode) {
        return BagQrLinks.lostAndFoundUrl(properties, bagCode);
    }

    private byte[] renderLabel(String bagCode) {
        byte[] qrPng = qr.encodePayload(publicLostAndFoundUrl(bagCode));
        return BagLabelArtwork.render(bagCode, qrPng);
    }

    @Transactional
    public BagLabelView voidLabel(String code) {
        staff.require(Role.ADMIN);
        BagLabel label = labels.findByCodeIgnoreCaseForUpdate(Texts.required(code, "Label code"))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Bag label was not found."));
        if (label.getStatus() != BagLabelStatus.UNUSED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only unused labels can be voided.");
        }
        label.setStatus(BagLabelStatus.VOID);
        return toView(label);
    }

    /**
     * Locks an UNUSED label and marks it CLAIMED. Call {@link #attachBag} after the bag row exists.
     */
    @Transactional
    public String claimUnused(String rawCode) {
        String code = Texts.required(rawCode, "Label code").trim();
        BagLabel label = labels.findByCodeIgnoreCaseForUpdate(code)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Bag label was not found."));
        if (label.getStatus() == BagLabelStatus.CLAIMED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This bag label has already been claimed.");
        }
        if (label.getStatus() == BagLabelStatus.VOID) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This bag label was voided and cannot be used.");
        }
        label.setStatus(BagLabelStatus.CLAIMED);
        label.setClaimedAt(Instant.now());
        return label.getCode();
    }

    @Transactional
    public void attachBag(String code, Long bagId) {
        BagLabel label = labels.findByCodeIgnoreCase(code)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Bag label was not found."));
        label.setClaimedBagId(bagId);
    }

    /**
     * Batch ids are {@code YYYYMMDD} + zero-padded sequence starting at {@code 001}
     * (e.g. {@code 20261207001}), scoped to the ops calendar day in EAT.
     */
    private String nextBatchId() {
        String day = LocalDate.now(OPS_ZONE).format(BATCH_DAY);
        int next = labels.findMaxBatchIdMatching(day + "%")
                .map(existing -> parseBatchSeq(existing, day) + 1)
                .orElse(1);
        if (next > MAX_BATCH_SEQ) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Daily batch limit reached (" + MAX_BATCH_SEQ + "). Try again tomorrow.");
        }
        return day + String.format("%0" + BATCH_SEQ_WIDTH + "d", next);
    }

    private static int parseBatchSeq(String batchId, String dayPrefix) {
        if (batchId == null || !batchId.startsWith(dayPrefix) || batchId.length() <= dayPrefix.length()) {
            return 0;
        }
        String suffix = batchId.substring(dayPrefix.length());
        try {
            return Integer.parseInt(suffix);
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private static BagLabelStatus parseStatus(String status) {
        try {
            return BagLabelStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unknown bag label status.");
        }
    }

    private BagLabelBatchView toBatch(String batchId, List<BagLabel> created) {
        List<BagLabelView> views = created.stream().map(this::toView).toList();
        List<String> codes = created.stream().map(BagLabel::getCode).toList();
        return new BagLabelBatchView(batchId, created.size(), codes, views);
    }

    private BagLabelView toView(BagLabel label) {
        return new BagLabelView(
                label.getId(),
                label.getCode(),
                label.getBatchId(),
                label.getStatus().name(),
                label.getCreatedAt().toString(),
                label.getCreatedBy(),
                label.getClaimedAt() == null ? null : label.getClaimedAt().toString(),
                label.getClaimedBagId()
        );
    }
}
