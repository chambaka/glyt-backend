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
import org.springframework.mock.web.MockMultipartFile;
import tz.co.chambaka.glyt.domain.Bag;
import tz.co.chambaka.glyt.domain.Shipment;
import tz.co.chambaka.glyt.domain.ShipmentDocument;
import tz.co.chambaka.glyt.domain.UserAccount;
import tz.co.chambaka.glyt.domain.enums.BagStatus;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.domain.enums.ShipmentDocumentType;
import tz.co.chambaka.glyt.domain.enums.ShipmentStatus;
import tz.co.chambaka.glyt.repo.BagRepository;
import tz.co.chambaka.glyt.repo.ShipmentDocumentRepository;
import tz.co.chambaka.glyt.repo.ShipmentRepository;
import tz.co.chambaka.glyt.repo.UserAccountRepository;
import tz.co.chambaka.glyt.storage.ObjectStore;
import tz.co.chambaka.glyt.support.ServiceTestData;
import tz.co.chambaka.glyt.support.TestFixtures;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.CreateShipmentRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.ShipmentView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.UpdateShipmentSettlementRequest;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ShipmentServiceTest {

    @Mock ShipmentRepository shipments;
    @Mock ShipmentDocumentRepository documents;
    @Mock BagRepository bags;
    @Mock UserAccountRepository users;
    @Mock StaffContext staff;
    @Mock CodeGenerator codes;
    @Mock ObjectStore objects;
    @Mock NotificationService notifications;
    @Mock Journal journal;

    private ShipmentService service;
    private UserAccount kia;
    private UserAccount finance;

    @BeforeEach
    void setUp() {
        service = new ShipmentService(shipments, documents, bags, users, staff, codes, objects, notifications, journal);
        kia = TestFixtures.staff(Role.KIA_OFFICER, "KIA");
        finance = TestFixtures.staff(Role.FINANCE_OFFICER, null);
        finance.setId(9L);
        finance.setEmail("finance@golyt.co.tz");
        when(codes.next("shipment", "SHP-", 5)).thenReturn("SHP-00001");
        when(shipments.save(any(Shipment.class))).thenAnswer(ServiceTestData.assignId(1L));
        when(users.findAll()).thenReturn(List.of(kia, finance));
    }

    private static void api(Runnable action, HttpStatus status, String message) {
        ApiException ex = ServiceTestData.expectApi(action);
        assertThat(ex.status()).isEqualTo(status);
        assertThat(ex.getMessage()).contains(message);
    }

    private Shipment shipment(ShipmentStatus status) {
        Shipment shipment = new Shipment();
        shipment.setId(1L);
        shipment.setCode("SHP-00001");
        shipment.setStatus(status);
        shipment.setCreatedBy(kia);
        shipment.setBagCount(1);
        shipment.setTotalWeightKg(18);
        when(shipments.findById(1L)).thenReturn(Optional.of(shipment));
        when(bags.findByShipmentId(1L)).thenReturn(List.of());
        when(documents.findByShipmentIdOrderByUploadedAtAsc(1L)).thenReturn(List.of());
        return shipment;
    }

    @Test
    void createAttachesSealedBagsAndComputesTotals() {
        when(staff.account()).thenReturn(kia);
        Bag bag = ServiceTestData.bag(7L, BagStatus.SEALED);
        bag.setWeightKg(12.5);
        when(bags.findById(7L)).thenReturn(Optional.of(bag));

        ShipmentView view = service.create(new CreateShipmentRequest(List.of(7L), "Pilot cargo"));

        assertThat(view.code()).isEqualTo("SHP-00001");
        assertThat(view.status()).isEqualTo("DRAFT");
        assertThat(view.bagCount()).isEqualTo(1);
        assertThat(view.totalWeightKg()).isEqualTo(12.5);
        assertThat(bag.getShipment()).isNotNull();
        verify(staff).require(Role.ADMIN, Role.KIA_OFFICER);
    }

    @Test
    void submitNotifiesFinance() {
        when(staff.account()).thenReturn(kia);
        Shipment shipment = shipment(ShipmentStatus.DRAFT);
        Bag bag = ServiceTestData.bag(7L, BagStatus.SEALED);
        when(bags.findByShipmentId(1L)).thenReturn(List.of(bag));

        ShipmentView view = service.submit(1L);

        assertThat(view.status()).isEqualTo("SUBMITTED");
        assertThat(shipment.getSubmittedAt()).isNotNull();
        verify(notifications).enqueue(eq("EMAIL"), eq("finance@golyt.co.tz"), eq("SHIPMENT_SUBMITTED"), contains("SHP-00001"));
    }

    @Test
    void paymentCompletedRequiresAllDocuments() {
        when(staff.account()).thenReturn(finance);
        shipment(ShipmentStatus.SUBMITTED);
        when(documents.existsByShipmentIdAndDocumentType(eq(1L), any())).thenReturn(false);

        api(() -> service.markPaymentCompleted(1L), HttpStatus.BAD_REQUEST, "Upload all required documents");
    }

    @Test
    void paymentCompletedOpensDispatchGate() {
        when(staff.account()).thenReturn(finance);
        Shipment shipment = shipment(ShipmentStatus.SUBMITTED);
        when(documents.existsByShipmentIdAndDocumentType(1L, ShipmentDocumentType.INVOICE)).thenReturn(true);
        when(documents.existsByShipmentIdAndDocumentType(1L, ShipmentDocumentType.AWB)).thenReturn(true);
        when(documents.existsByShipmentIdAndDocumentType(1L, ShipmentDocumentType.PAYMENT_PROOF)).thenReturn(true);
        when(documents.existsByShipmentIdAndDocumentType(1L, ShipmentDocumentType.AIRLINE_PAYMENT_RECEIPT)).thenReturn(true);
        when(documents.existsByShipmentIdAndDocumentType(1L, ShipmentDocumentType.LPO)).thenReturn(false);

        ShipmentView view = service.markPaymentCompleted(1L);

        assertThat(view.status()).isEqualTo("PAYMENT_COMPLETED");
        assertThat(view.paymentGateOpen()).isTrue();
        assertThat(shipment.getPaymentCompletedBy()).isSameAs(finance);
        verify(notifications).enqueue(eq("EMAIL"), eq(kia.getEmail()), eq("SHIPMENT_PAYMENT_COMPLETED"), contains("SHP-00001"));
    }

    @Test
    void paymentCompletedDoesNotRequireLpo() {
        when(staff.account()).thenReturn(finance);
        shipment(ShipmentStatus.SUBMITTED);
        when(documents.existsByShipmentIdAndDocumentType(1L, ShipmentDocumentType.INVOICE)).thenReturn(true);
        when(documents.existsByShipmentIdAndDocumentType(1L, ShipmentDocumentType.AWB)).thenReturn(true);
        when(documents.existsByShipmentIdAndDocumentType(1L, ShipmentDocumentType.PAYMENT_PROOF)).thenReturn(true);
        when(documents.existsByShipmentIdAndDocumentType(1L, ShipmentDocumentType.AIRLINE_PAYMENT_RECEIPT)).thenReturn(false);
        when(documents.existsByShipmentIdAndDocumentType(1L, ShipmentDocumentType.LPO)).thenReturn(true);

        api(() -> service.markPaymentCompleted(1L), HttpStatus.BAD_REQUEST, "AIRLINE_PAYMENT_RECEIPT");
    }

    @Test
    void updateSettlementDetailsStoresFields() {
        when(staff.account()).thenReturn(finance);
        Shipment shipment = shipment(ShipmentStatus.SUBMITTED);

        ShipmentView view = service.updateSettlementDetails(1L, new UpdateShipmentSettlementRequest(
                125000L, "tzs", "INV-9", "AWB-44", "REF-77"
        ));

        assertThat(shipment.getSupplierAmountMinor()).isEqualTo(125000L);
        assertThat(shipment.getSupplierCurrency()).isEqualTo("TZS");
        assertThat(shipment.getInvoiceNumber()).isEqualTo("INV-9");
        assertThat(shipment.getAwbNumber()).isEqualTo("AWB-44");
        assertThat(shipment.getPaymentReference()).isEqualTo("REF-77");
        assertThat(view.supplierAmountMinor()).isEqualTo(125000L);
        assertThat(view.supplierCurrency()).isEqualTo("TZS");
        assertThat(view.invoiceNumber()).isEqualTo("INV-9");
        assertThat(view.awbNumber()).isEqualTo("AWB-44");
        assertThat(view.paymentReference()).isEqualTo("REF-77");
    }

    @Test
    void uploadDocumentStoresFile() throws Exception {
        when(staff.account()).thenReturn(finance);
        shipment(ShipmentStatus.SUBMITTED);
        when(documents.findByShipmentIdAndDocumentType(1L, ShipmentDocumentType.LPO)).thenReturn(Optional.empty());
        when(documents.save(any(ShipmentDocument.class))).thenAnswer(invocation -> {
            ShipmentDocument doc = invocation.getArgument(0);
            doc.setId(3L);
            return doc;
        });
        MockMultipartFile file = new MockMultipartFile("file", "lpo.pdf", "application/pdf", "pdf".getBytes());

        var view = service.uploadDocument(1L, "LPO", file);

        assertThat(view.documentType()).isEqualTo("LPO");
        assertThat(view.originalFilename()).isEqualTo("lpo.pdf");
        verify(objects).put(contains("shipments/SHP-00001/lpo-"), any(), eq("application/pdf"));
    }

    @Test
    void assertBagsPaidForDispatchRejectsUnpaid() {
        Bag bag = ServiceTestData.bag(1L, BagStatus.SEALED);
        Shipment shipment = new Shipment();
        shipment.setCode("SHP-9");
        shipment.setStatus(ShipmentStatus.SUBMITTED);
        bag.setShipment(shipment);

        api(() -> service.assertBagsPaidForDispatch(List.of(bag)), HttpStatus.BAD_REQUEST, "Payment Completed");
    }

    @Test
    void assertBagsPaidForDispatchRejectsMissingShipment() {
        Bag bag = ServiceTestData.bag(1L, BagStatus.SEALED);
        api(() -> service.assertBagsPaidForDispatch(List.of(bag)), HttpStatus.BAD_REQUEST, "no Finance shipment");
    }

    @Test
    void markDispatchedUpdatesPaidShipments() {
        when(staff.account()).thenReturn(kia);
        Shipment shipment = shipment(ShipmentStatus.PAYMENT_COMPLETED);
        Bag bag = ServiceTestData.bag(1L, BagStatus.SEALED);
        bag.setShipment(shipment);

        service.markDispatchedForBags(List.of(bag), kia);

        assertThat(shipment.getStatus()).isEqualTo(ShipmentStatus.DISPATCHED);
        assertThat(shipment.getDispatchedAt()).isNotNull();
    }

    @Test
    void createRejectsNonKia() {
        doThrow(new ApiException(HttpStatus.FORBIDDEN, "no")).when(staff).require(Role.ADMIN, Role.KIA_OFFICER);
        api(() -> service.create(new CreateShipmentRequest(List.of(1L), null)), HttpStatus.FORBIDDEN, "no");
        verify(shipments, never()).save(any());
    }

    @Test
    void paymentCompletedRejectsNonFinance() {
        doThrow(new ApiException(HttpStatus.FORBIDDEN, "no")).when(staff).require(Role.ADMIN, Role.FINANCE_OFFICER);
        api(() -> service.markPaymentCompleted(1L), HttpStatus.FORBIDDEN, "no");
    }
}
