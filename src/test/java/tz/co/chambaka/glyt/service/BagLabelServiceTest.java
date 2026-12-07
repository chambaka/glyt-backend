package tz.co.chambaka.glyt.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import tz.co.chambaka.glyt.domain.BagLabel;
import tz.co.chambaka.glyt.domain.UserAccount;
import tz.co.chambaka.glyt.domain.enums.BagLabelStatus;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.BagLabelRepository;
import tz.co.chambaka.glyt.support.ServiceTestData;
import tz.co.chambaka.glyt.support.TestFixtures;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.AllocateBagLabelsRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.BagLabelBatchView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.BagLabelView;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BagLabelServiceTest {

    @Mock BagLabelRepository labels;
    @Mock CodeGenerator codes;
    @Mock StaffContext staff;
    @Mock QrService qr;

    private BagLabelService service;
    private UserAccount actor;

    /** Minimal valid 1×1 PNG so composite artwork can ImageIO.read mocks. */
    private static final byte[] TINY_PNG = java.util.Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
    );

    @BeforeEach
    void setUp() {
        service = new BagLabelService(labels, codes, staff, qr, TestFixtures.appProperties());
        actor = TestFixtures.staff(Role.ADMIN, "HQ");
        actor.setId(3L);
        when(staff.account()).thenReturn(actor);
        AtomicInteger seq = new AtomicInteger(0);
        when(codes.next("bag", "BG-", 6)).thenAnswer(inv -> "BG-" + String.format("%06d", seq.incrementAndGet()));
        when(qr.encodePayload(any())).thenReturn(TINY_PNG);
        when(labels.saveAll(anyList())).thenAnswer(inv -> {
            List<BagLabel> saved = inv.getArgument(0);
            long id = 1;
            for (BagLabel label : saved) {
                label.setId(id++);
            }
            return saved;
        });
    }

    private static void api(Runnable action, HttpStatus status, String message) {
        ApiException ex = ServiceTestData.expectApi(action);
        assertThat(ex.status()).isEqualTo(status);
        assertThat(ex.getMessage()).contains(message);
    }

    @Test
    void allocateCreatesUnusedBatch() {
        when(labels.findMaxBatchIdMatching(any())).thenReturn(Optional.empty());

        BagLabelBatchView batch = service.allocate(new AllocateBagLabelsRequest(3));

        assertThat(batch.count()).isEqualTo(3);
        assertThat(batch.codes()).containsExactly("BG-000001", "BG-000002", "BG-000003");
        assertThat(batch.batchId()).matches("\\d{8}001");
        ArgumentCaptor<List<BagLabel>> saved = ArgumentCaptor.forClass(List.class);
        verify(labels).saveAll(saved.capture());
        assertThat(saved.getValue()).allMatch(label -> label.getStatus() == BagLabelStatus.UNUSED);
        assertThat(saved.getValue()).allMatch(label -> label.getCreatedBy().equals(3L));
        assertThat(saved.getValue()).allMatch(label -> batch.batchId().equals(label.getBatchId()));
    }

    @Test
    void allocateIncrementsDailyBatchSequence() {
        when(labels.findMaxBatchIdMatching(any())).thenAnswer(inv -> {
            String pattern = inv.getArgument(0);
            String day = pattern.replace("%", "");
            return Optional.of(day + "002");
        });

        BagLabelBatchView batch = service.allocate(new AllocateBagLabelsRequest(1));

        assertThat(batch.batchId()).matches("\\d{8}003");
    }

    @Test
    void allocateRejectsOutOfRange() {
        api(() -> service.allocate(new AllocateBagLabelsRequest(0)), HttpStatus.BAD_REQUEST, "Allocate between");
        api(() -> service.allocate(new AllocateBagLabelsRequest(501)), HttpStatus.BAD_REQUEST, "Allocate between");
        api(() -> service.allocate(null), HttpStatus.BAD_REQUEST, "Allocate between");
        verify(labels, never()).saveAll(anyList());
    }

    @Test
    void claimUnusedMarksClaimed() {
        BagLabel label = unused("BG-000010");
        when(labels.findByCodeIgnoreCaseForUpdate("bg-000010")).thenReturn(Optional.of(label));

        assertThat(service.claimUnused(" bg-000010 ")).isEqualTo("BG-000010");
        assertThat(label.getStatus()).isEqualTo(BagLabelStatus.CLAIMED);
        assertThat(label.getClaimedAt()).isNotNull();
    }

    @Test
    void claimRejectsAlreadyClaimedOrVoid() {
        BagLabel claimed = unused("BG-1");
        claimed.setStatus(BagLabelStatus.CLAIMED);
        when(labels.findByCodeIgnoreCaseForUpdate("BG-1")).thenReturn(Optional.of(claimed));
        api(() -> service.claimUnused("BG-1"), HttpStatus.BAD_REQUEST, "already been claimed");

        BagLabel voided = unused("BG-2");
        voided.setStatus(BagLabelStatus.VOID);
        when(labels.findByCodeIgnoreCaseForUpdate("BG-2")).thenReturn(Optional.of(voided));
        api(() -> service.claimUnused("BG-2"), HttpStatus.BAD_REQUEST, "voided");

        when(labels.findByCodeIgnoreCaseForUpdate("NOPE")).thenReturn(Optional.empty());
        api(() -> service.claimUnused("NOPE"), HttpStatus.BAD_REQUEST, "not found");
    }

    @Test
    void voidOnlyUnused() {
        BagLabel label = unused("BG-9");
        when(labels.findByCodeIgnoreCaseForUpdate("BG-9")).thenReturn(Optional.of(label));
        BagLabelView view = service.voidLabel("BG-9");
        assertThat(view.status()).isEqualTo("VOID");
        assertThat(label.getStatus()).isEqualTo(BagLabelStatus.VOID);

        BagLabel claimed = unused("BG-8");
        claimed.setStatus(BagLabelStatus.CLAIMED);
        when(labels.findByCodeIgnoreCaseForUpdate("BG-8")).thenReturn(Optional.of(claimed));
        api(() -> service.voidLabel("BG-8"), HttpStatus.BAD_REQUEST, "Only unused");
    }

    @Test
    void zipBatchContainsPngEntries() throws Exception {
        BagLabel a = unused("BG-000001");
        a.setBatchId("batch-1");
        BagLabel b = unused("BG-000002");
        b.setBatchId("batch-1");
        when(labels.findByBatchIdOrderByCodeAsc("batch-1")).thenReturn(List.of(a, b));

        byte[] zipBytes = service.zipBatch("batch-1");
        assertThat(zipBytes).isNotEmpty();
        try (ZipInputStream zip = new ZipInputStream(new java.io.ByteArrayInputStream(zipBytes))) {
            assertThat(zip.getNextEntry().getName()).isEqualTo("BG-000001.png");
            assertThat(zip.getNextEntry().getName()).isEqualTo("BG-000002.png");
            assertThat(zip.getNextEntry()).isNull();
        }
        verify(qr).encodePayload("http://localhost:8080/#/lost-and-found?bag=BG-000001");
        verify(qr).encodePayload("http://localhost:8080/#/lost-and-found?bag=BG-000002");
        verify(qr, org.mockito.Mockito.times(2)).encodePayload(any());
    }

    @Test
    void publicLostAndFoundUrlUsesOpsBase() {
        assertThat(service.publicLostAndFoundUrl("BG-9"))
                .isEqualTo("http://localhost:8080/#/lost-and-found?bag=BG-9");
    }

    @Test
    void zipFailsForUnknownBatch() {
        when(labels.findByBatchIdOrderByCodeAsc("missing")).thenReturn(List.of());
        api(() -> service.zipBatch("missing"), HttpStatus.NOT_FOUND, "batch was not found");
    }

    @Test
    void attachBagSetsClaimedBagId() {
        BagLabel label = unused("BG-3");
        label.setStatus(BagLabelStatus.CLAIMED);
        when(labels.findByCodeIgnoreCase("BG-3")).thenReturn(Optional.of(label));
        service.attachBag("BG-3", 99L);
        assertThat(label.getClaimedBagId()).isEqualTo(99L);
    }

    private static BagLabel unused(String code) {
        BagLabel label = new BagLabel();
        label.setId(1L);
        label.setCode(code);
        label.setBatchId("batch");
        label.setStatus(BagLabelStatus.UNUSED);
        label.setCreatedAt(Instant.now());
        label.setCreatedBy(3L);
        return label;
    }
}
