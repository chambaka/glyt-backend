package tz.co.chambaka.glyt.web.dto;

import java.util.List;
import java.time.Instant;

public final class GlytDtos {
    private GlytDtos() {}

    public record LoginRequest(String email, String password) {}

    public record LoginResponse(String token, String refreshToken, long expiresIn, boolean mustChangePassword, UserView user) {}

    public record RefreshRequest(String refreshToken) {}

    public record ForgotRequest(String email) {}

    public record MessageResponse(String message, String resetToken) {}

    public record ResetRequest(String token, String password) {}

    public record ChangePasswordRequest(String currentPassword, String newPassword) {}

    public record ScanRequest(String code) {}

    public record UserView(
            long id,
            String fullName,
            String email,
            String phone,
            String role,
            String location,
            boolean active,
            boolean mustChangePassword
    ) {}

    public record UserWrite(
            String fullName,
            String email,
            String phone,
            String password,
            String role,
            String location,
            Boolean active
    ) {}

    public record CustomerInput(
            String fullName,
            String phone,
            String email,
            String nationality,
            String passportNumber
    ) {}

    public record BookingInput(
            Long customerId,
            Long quotationId,
            String internationalArrivalFlight,
            String kiaArrivalDate,
            String zanzibarTravelDate,
            String zanzibarDepartureDate,
            String zanzibarFlight,
            String tourOperator,
            String bookingReference,
            String zanzibarHotel,
            String notes,
            String channel,
            String acquisitionSource,
            String referralCode,
            Integer estimatedBagCount,
            Double estimatedWeightKgPerBag,
            String countryOfResidence,
            Boolean termsAccepted,
            Boolean personalEffectsDeclared
    ) {}

    public record BagInput(
            String bagType,
            String color,
            Double weightKg,
            String description,
            String originalAirlineTag
    ) {}

    public record CreateBagRequest(Long bookingId, BagInput bag, String labelCode) {
        public CreateBagRequest(Long bookingId, BagInput bag) {
            this(bookingId, bag, null);
        }
    }

    public record AllocateBagLabelsRequest(Integer count) {}

    public record BagLabelView(
            long id,
            String code,
            String batchId,
            String status,
            String createdAt,
            Long createdBy,
            String claimedAt,
            Long claimedBagId
    ) {}

    public record BagLabelBatchView(
            String batchId,
            int count,
            List<String> codes,
            List<BagLabelView> labels
    ) {}

    public record QrResolveResult(String type, String code, BagDetail bag) {}

    public interface Located {
        Double latitude();
        Double longitude();
        Double accuracyMeters();
        Instant capturedAt();
        String overrideReason();
        default LocationFix fix() { return new LocationFix(latitude(), longitude(), accuracyMeters(), capturedAt(), overrideReason()); }
    }
    public record LocationFix(Double latitude, Double longitude, Double accuracyMeters, Instant capturedAt, String overrideReason) implements Located {}
    public record FailDeliveryRequest(String reason, Double latitude, Double longitude, Double accuracyMeters, Instant capturedAt, String overrideReason) implements Located {}
    public record AssignDeliveryRequest(Long bagId, Long driverUserId, String notes) {}

    public record ReceiveRequest(Double weightKg, String condition, boolean prohibitedConfirmed, String damageNote,
            Double latitude, Double longitude, Double accuracyMeters, Instant capturedAt, String overrideReason) implements Located {
        public ReceiveRequest(Double weightKg, String condition, boolean prohibitedConfirmed, String damageNote) {
            this(weightKg, condition, prohibitedConfirmed, damageNote, null, null, null, null, null);
        }
    }

    public record SealRequest(String sealNumber, String condition, boolean acceptOverweight, String damageNote) {}

    public record ZnzReceiveRequest(String sealObserved,
            boolean sealIntact,
            boolean sealDamaged,
            String condition,
            String exceptionNote,
            Double latitude, Double longitude, Double accuracyMeters, Instant capturedAt, String overrideReason) implements Located {
        public ZnzReceiveRequest(String sealObserved, boolean sealIntact, boolean sealDamaged, String condition, String exceptionNote) {
            this(sealObserved, sealIntact, sealDamaged, condition, exceptionNote, null, null, null, null, null);
        }
    }

    public record StoreRequest(String storageCode) {}

    public record ReleaseRequest(String collectedBy, boolean idVerified, String notes, boolean confirmed) {}

    /** Hotel POD — hotel staff full name + date (BRD v2 §20). */
    public record DeliverHotelRequest(String hotelStaffFullName,
            String handoverDate,
            boolean authorityVerified,
            String notes,
            Double latitude, Double longitude, Double accuracyMeters, Instant capturedAt, String overrideReason) implements Located {
        public DeliverHotelRequest(String hotelStaffFullName, String handoverDate, boolean authorityVerified, String notes) {
            this(hotelStaffFullName, handoverDate, authorityVerified, notes, null, null, null, null, null);
        }
    }

    public record ConfirmDepartureRequest(String notes,
            Double latitude, Double longitude, Double accuracyMeters, Instant capturedAt, String overrideReason) implements Located {
        public ConfirmDepartureRequest(String notes) {
            this(notes, null, null, null, null, null);
        }
    }

    public record CorrectRequest(String status, String reason, String storageCode) {}

    public record CreateManifestRequest(
            String airline,
            String flightNumber,
            String manifestDate,
            String route,
            String notes
    ) {}

    public record AddBagsRequest(List<Long> bagIds) {}

    public record ExceptionRequest(Long bagId, String type, String description, String priority, Long assignedToId) {}

    public record ResolveRequest(String notes) {}

    public record ExceptionUpdateRequest(String description, String priority, Long assignedToId) {}

    public record CustomerView(
            long id,
            String fullName,
            String phone,
            String email,
            String nationality,
            String passportNumber,
            String internationalArrivalFlight,
            String kiaArrivalDate,
            String zanzibarTravelDate,
            String zanzibarDepartureDate,
            String zanzibarFlight,
            String tourOperator,
            String bookingReference,
            String zanzibarHotel,
            String notes,
            long bookingId,
            String bookingNumber,
            String bagTravelEarliest,
            String bagTravelLatest
    ) {}

    public record CustomerRecord(long id, String customerNumber, String fullName, String phone, String email, String nationality, String passportNumber) {}

    public record BookingView(
            long id,
            String bookingNumber,
            long customerId,
            String customerName,
            String status,
            Long quotationId,
            String internationalArrivalFlight,
            String kiaArrivalDate,
            String zanzibarTravelDate,
            String zanzibarDepartureDate,
            String zanzibarFlight,
            String tourOperator,
            String bookingReference,
            String zanzibarHotel,
            String notes,
            String bagTravelEarliest,
            String bagTravelLatest,
            String channel,
            String acquisitionSource,
            String referralCode,
            Integer estimatedBagCount,
            Double estimatedWeightKgPerBag,
            boolean amendmentApproved,
            String intakeHoldReason,
            Long partnerId
    ) {}

    public record PhotoView(long id, String stage, String capturedAt, String capturedBy) {}

    public record CustodyView(
            long id,
            String eventType,
            String userName,
            String location,
            String notes,
            String sealNumber,
            String previousStatus,
            String newStatus,
            String createdAt, Double latitude, Double longitude, Double accuracyMeters,
            Instant capturedAt, boolean locationValid, String validationNote
    ) {}

    public record AuditView(
            long id,
            String userName,
            String location,
            String action,
            String previousValue,
            String newValue,
            String createdAt
    ) {}

    public record ExceptionView(
            long id,
            long bagId,
            String bagCode,
            String type,
            String typeLabel,
            String description,
            String priority,
            String status,
            String location,
            String raisedBy,
            String assignedTo,
            String resolutionNotes,
            String resolvedBy,
            String resolvedAt,
            String createdAt,
            String dueAt,
            boolean overdue,
            long ageHours
    ) {}

    public record ManifestBrief(long id, String number, String airline, String flightNumber, String status) {}

    public record BagSummary(
            long id,
            String code,
            String customerName,
            String phone,
            String status,
            String statusLabel,
            String exceptionState,
            String currentLocation,
            String storageCode,
            String sealNumber,
            double weightKg,
            String updatedAt,
            String manifestNumber,
            String airline,
            String flightNumber,
            String zanzibarTravelDate,
            String zanzibarDepartureDate,
            String bagTravelEarliest,
            String bagTravelLatest
    ) {}

    public record BagDetail(
            long id,
            String code,
            String trackingUrl,
            String shareMessage,
            String status,
            String statusLabel,
            String customerStatusLabel,
            String exceptionState,
            String bagType,
            String color,
            double weightKg,
            String description,
            String originalAirlineTag,
            String sealNumber,
            String condition,
            boolean prohibitedConfirmed,
            String currentLocation,
            String storageCode,
            CustomerView customer,
            ManifestBrief manifest,
            List<PhotoView> photos,
            List<CustodyView> custody,
            List<AuditView> audits,
            List<ExceptionView> exceptions,
            List<String> allowedActions,
            String createdAt,
            String updatedAt
    ) {}

    public record ManifestBag(
            long id,
            String code,
            String customerName,
            double weightKg,
            String sealNumber,
            String status,
            String statusLabel,
            String zanzibarTravelDate,
            String zanzibarDepartureDate,
            String bagTravelEarliest,
            String bagTravelLatest
    ) {}

    public record ManifestView(
            long id,
            String number,
            String manifestDate,
            String route,
            String airline,
            String flightNumber,
            String notes,
            String status,
            String preparedBy,
            String handoverAt,
            String departedAt,
            String departureNotes,
            int bagCount,
            double totalWeight,
            int receivedCount,
            List<ManifestBag> bags,
            List<ManifestBag> eligible
    ) {}

    public record StorageSlot(long id, String code, String status, Long bagId, String bagCode, String customerName, String arrivalDate, String expectedCollection) {}

    public record AlertView(String level, String message, Long bagId, String bagCode) {}

    public record DashboardView(
            long receivedToday,
            long readyForAirline,
            long inAirlineCustody,
            long zanzibarStorage,
            long readyForCollection,
            long openExceptions,
            long handedToday,
            long receivedZnzToday,
            long collectedToday,
            List<BagSummary> recent,
            List<AlertView> alerts
    ) {}

    public record CommandCentreView(
            String period,
            String from,
            String to,
            String asOf,
            String dataFreshness,
            String route,
            Long partnerId,
            CommercialKpis commercial,
            FinanceCashKpis finance,
            List<PipelineStage> pipeline,
            long activeCustody,
            long deliveredExcluded,
            OpsKpis operations,
            List<DepartmentCard> departments,
            List<ActionItem> actionCentre,
            IntegrityKpis integrity,
            List<PartnerPeriodRow> partners
    ) {}

    public record CommercialKpis(
            long salesVolume,
            long salesValueMinor,
            long recognizedRevenueMinor,
            long customersCount,
            long cancelledBookings,
            String currency,
            List<ChannelSplit> channelSplit,
            Double salesGrowthRate,
            Double revenueGrowthRate
    ) {}

    public record ChannelSplit(String channel, long bookings, long revenueMinor) {}

    public record FinanceCashKpis(
            long collectionsMinor,
            long refundsMinor,
            long supplierPaidMinor,
            long contributionMinor,
            String currency,
            String basis
    ) {}

    public record PipelineStage(String key, String label, long count) {}

    public record OpsKpis(
            long deliveriesCompleted,
            long deliveriesFailed,
            long openExceptions,
            long overdueExceptions,
            Double slaCompliancePercent
    ) {}

    public record DepartmentCard(
            String key,
            String label,
            long primaryCount,
            String primaryLabel,
            long secondaryCount,
            String secondaryLabel,
            String deepLink
    ) {}

    public record ActionItem(
            String id,
            String category,
            String title,
            String priority,
            String owner,
            String createdAt,
            String dueAt,
            boolean overdue,
            long ageHours,
            String deepLink
    ) {}

    public record IntegrityKpis(
            long geofenceFailures,
            long locationOverrides,
            long recentInvalidEvents
    ) {}

    public record PartnerPeriodRow(
            long partnerId,
            String partnerName,
            long bookings,
            long paidBookings,
            long revenueMinor,
            long openIssues
    ) {}

    public record NamedCount(String label, long count) {}

    public record NamedAmount(String label, long amountMinor) {}

    public record DayPoint(String date, long bookings, long revenueMinor) {}

    /** Chart-ready analytics for the Reports console. */
    public record ReportsAnalyticsView(
            String from,
            String to,
            String currency,
            long bookingsTotal,
            long paidRevenueMinor,
            long openExceptions,
            long bagsInCustody,
            List<DayPoint> bookingsTrend,
            List<NamedCount> channelBookings,
            List<NamedAmount> channelRevenue,
            List<NamedCount> bagStatus,
            List<NamedCount> exceptionTypes,
            List<NamedCount> paymentStatus,
            List<NamedAmount> partnerRevenue
    ) {}

    public record SearchHit(
            String type,
            String id,
            String title,
            String subtitle,
            String deepLink
    ) {}

    public record SearchResults(String query, List<SearchHit> hits) {}

    public record TimelineStep(String label, boolean done) {}

    public record PickupView(String name, String place, String hours, String phone, String whatsapp) {}

    public record PublicTrack(String bagCode, String status, String lastUpdated, List<TimelineStep> timeline, PickupView pickup) {}

    /**
     * Public Lost &amp; Found report. {@code path} may be {@code UNIFIED} (preferred),
     * or legacy {@code GOLYT} / {@code NON_GOLYT}. {@code honeypot} must be blank.
     */
    public record LostAndFoundRequest(
            String path,
            String fullName,
            String phone,
            String email,
            String lastSeenLocation,
            String bagDescription,
            String photoNote,
            String details,
            Boolean consent,
            String honeypot,
            String bagCode,
            String bookingNumber,
            String travelDate,
            String airlineFlight,
            String arrivalDate,
            String hotelName
    ) {}

    public record LostAndFoundResponse(String caseNumber, String message) {}

    public record CustomerRegisterRequest(
            String fullName,
            String email,
            String phone,
            String password,
            String nationality,
            String passportNumber,
            String preferredLanguage
    ) {}

    public record CustomerProfileView(
            long id,
            Long customerId,
            String fullName,
            String email,
            String phone,
            String preferredLanguage,
            boolean active
    ) {}

    public record CustomerAuthResponse(
            String token,
            String refreshToken,
            long expiresIn,
            CustomerProfileView user
    ) {}

    public record QuoteRequest(Integer bagCount, Double estimatedWeightKgPerBag) {}

    public record QuotationView(
            long id,
            String productCode,
            String productName,
            int bagCount,
            String currency,
            long totalAmountMinor,
            String expiresAt,
            String createdAt
    ) {}

    /** Public retail price (Ops → Configuration → Pricing). */
    public record RetailPriceView(
            String productCode,
            String productName,
            String description,
            String currency,
            long amountMinor,
            String unit
    ) {}

    /** Admin pricing settings: retail + Business Partner + walk-in + excess. */
    public record PricingConfigView(
            String productCode,
            String productName,
            String description,
            String currency,
            String unit,
            long retailAmountMinor,
            long wholesaleAmountMinor,
            long walkInAmountMinor,
            long excessPerKgMinor,
            String updatedAt
    ) {}

    public record PricingConfigWrite(
            Long retailAmountMinor,
            Long wholesaleAmountMinor,
            Long walkInAmountMinor,
            Long excessPerKgMinor,
            String currency,
            String unit,
            String productCode,
            String productName,
            String productDescription
    ) {}

    public record CustomerBookingRequest(
            Long quotationId,
            String internationalArrivalFlight,
            String kiaArrivalDate,
            String zanzibarTravelDate,
            String zanzibarDepartureDate,
            String zanzibarFlight,
            String tourOperator,
            String bookingReference,
            String zanzibarHotel,
            String notes,
            String channel,
            String acquisitionSource,
            String referralCode,
            Integer estimatedBagCount,
            Double estimatedWeightKgPerBag,
            String countryOfResidence,
            Boolean termsAccepted,
            Boolean personalEffectsDeclared
    ) {}

    public record SupportTicketRequest(String subject, String body, Long bagId) {}

    public record SupportTicketView(
            long id,
            String subject,
            String body,
            String status,
            Long bagId,
            String createdAt
    ) {}

    public record DeviceRegisterRequest(String deviceToken, String platform) {}

    public record DeviceRegisterResponse(long id, String platform, boolean active) {}

    public record PaymentInitiateRequest(
            String provider,
            Long bookingId,
            Long quotationId,
            Long amountMinor,
            String currency,
            String idempotencyKey
    ) {}

    public record PaymentWebhookRequest(
            String eventId,
            String externalRef,
            String status,
            String failureReason
    ) {}

    public record PaymentRefundRequest(Long amountMinor, String reason) {}

    public record PaymentView(
            long id,
            String provider,
            String status,
            String currency,
            long amountMinor,
            String externalRef,
            String idempotencyKey,
            String checkoutUrl,
            String receiptNumber,
            Long bookingId,
            String bookingNumber,
            Long quotationId,
            String customerEmail,
            String failureReason,
            String createdAt,
            String paidAt,
            Long refundAmountMinor,
            String refundedAt
    ) {}

    /** Light finance queue of paid customer revenue (Wave F UI). */
    public record RevenueQueueRow(
            long paymentId,
            Long bookingId,
            String bookingNumber,
            String channel,
            Long partnerId,
            String externalRef,
            long amountMinor,
            String currency,
            String status,
            String provider,
            String paidAt
    ) {}

    public record WorkloadView(
            long openExceptions,
            long overdueExceptions,
            long openSupportTickets,
            long pendingPayments,
            long bagsAtKia,
            long bagsAtZnz,
            long readyForCollection,
            List<StaffLoadRow> staffLoads,
            List<ExceptionView> slaQueue
    ) {}

    public record StaffLoadRow(long userId, String fullName, String role, String location, long openExceptions) {}

    public record LocationView(long id, String code, String name, String locationType, boolean active) {}

    public record LocationWrite(String code, String name, String locationType, Boolean active) {}

    public record StorageAdminView(long id, String code, String facilityCode, boolean active, boolean occupied, String bagCode) {}

    public record StorageWrite(String code, String facilityCode, Boolean active) {}

    public record SupportAdminView(
            long id,
            String subject,
            String body,
            String status,
            Long bagId,
            String bagCode,
            String customerName,
            String customerEmail,
            String assignedTo,
            String resolutionNotes,
            String createdAt,
            String resolvedAt
    ) {}

    public record SupportAssignRequest(Long assignedToId) {}

    public record SupportResolveRequest(String notes) {}

    public record AirlineView(
            long id,
            String code,
            String name,
            String country,
            boolean active,
            int sortOrder
    ) {}

    public record AirlineWrite(
            String code,
            String name,
            String country,
            Boolean active,
            Integer sortOrder
    ) {}

    public record KnownFlightView(
            long id,
            String code,
            String corridor,
            String routeNote,
            String airlineCode,
            String label,
            boolean active,
            int sortOrder
    ) {}

    public record KnownFlightWrite(
            String code,
            String corridor,
            String routeNote,
            String airlineCode,
            Boolean active,
            Integer sortOrder
    ) {}

    /** Create-or-return a flight for booking dropdowns. */
    public record KnownFlightEnsure(
            String corridor,
            String code,
            String routeNote
    ) {}

    public record KnownHotelView(
            long id,
            String name,
            String area,
            String label,
            boolean active,
            int sortOrder
    ) {}

    public record KnownHotelWrite(
            String name,
            String area,
            Boolean active,
            Integer sortOrder
    ) {}

    /** Create-or-return a hotel for booking dropdowns. */
    public record KnownHotelEnsure(
            String name,
            String area
    ) {}

    public record KnownTourOperatorView(
            long id,
            String name,
            String area,
            String label,
            boolean active,
            int sortOrder
    ) {}

    public record KnownTourOperatorWrite(
            String name,
            String area,
            Boolean active,
            Integer sortOrder
    ) {}

    /** Create-or-return a tour operator for booking dropdowns. */
    public record KnownTourOperatorEnsure(
            String name,
            String area
    ) {}

    public record CreateShipmentRequest(List<Long> bagIds, String notes) {}

    public record UpdateShipmentSettlementRequest(
            Long supplierAmountMinor,
            String supplierCurrency,
            String invoiceNumber,
            String awbNumber,
            String paymentReference
    ) {}

    public record ShipmentBagBrief(
            long id,
            String code,
            String customerName,
            String status,
            double weightKg,
            String sealNumber
    ) {}

    public record ShipmentDocumentView(
            long id,
            String documentType,
            String originalFilename,
            String contentType,
            String uploadedBy,
            String uploadedAt
    ) {}

    public record ShipmentView(
            long id,
            String code,
            String status,
            Long bookingId,
            String bookingNumber,
            int bagCount,
            double totalWeightKg,
            String notes,
            Long supplierAmountMinor,
            String supplierCurrency,
            String invoiceNumber,
            String awbNumber,
            String paymentReference,
            String createdBy,
            String submittedAt,
            String paymentCompletedAt,
            String paymentCompletedBy,
            String dispatchedAt,
            String createdAt,
            String updatedAt,
            List<ShipmentBagBrief> bags,
            List<ShipmentDocumentView> documents,
            List<String> missingDocumentTypes,
            boolean paymentGateOpen
    ) {}

    public record PartnerRegisterRequest(
            String legalName,
            String country,
            String contactPerson,
            String email,
            String phone,
            String registrationDetails,
            String password
    ) {}

    public record PartnerCreateRequest(
            String legalName,
            String country,
            String contactPerson,
            String email,
            String phone,
            String registrationDetails,
            String password,
            String referralCode,
            Long wholesaleRateMinor,
            String currency,
            String status
    ) {}

    public record PartnerAssignRateRequest(Long wholesaleRateMinor, String currency) {}

    public record PartnerLicenceRejectRequest(String reason) {}

    /** Partner self-service profile fields (email, referral code, and wholesale rate stay admin-managed). */
    public record PartnerProfileUpdateRequest(
            String displayName,
            String contactPerson,
            String phone,
            String brandPrimary
    ) {}

    public record PartnerView(
            long id,
            String legalName,
            String displayName,
            String brandPrimary,
            String country,
            String contactPerson,
            String email,
            String phone,
            String registrationDetails,
            String status,
            String referralCode,
            Long wholesaleRateMinor,
            String currency,
            boolean active,
            String licenceStatus,
            String licenceFileName,
            String licenceContentType,
            String licenceUploadedAt,
            String licenceRejectionReason,
            String licenceReviewedAt,
            String licenceReviewedBy,
            boolean licenceOnFile,
            String createdAt,
            String updatedAt
    ) {}

    public record PartnerAuthResponse(
            String token,
            long expiresIn,
            PartnerView partner
    ) {}

    public record PartnerBookingRequest(
            String travellerFullName,
            String travellerPhone,
            String travellerEmail,
            String travellerNationality,
            String travellerPassportNumber,
            Integer bagCount,
            Long quotationId,
            String internationalArrivalFlight,
            String kiaArrivalDate,
            String zanzibarTravelDate,
            String zanzibarDepartureDate,
            String zanzibarFlight,
            String tourOperator,
            String bookingReference,
            String zanzibarHotel,
            String notes,
            Integer estimatedBagCount,
            Double estimatedWeightKgPerBag,
            String countryOfResidence,
            Boolean termsAccepted,
            Boolean personalEffectsDeclared,
            String packageMode,
            Long guestFacingAmountMinor,
            String guestFacingCurrency
    ) {}

    public record PartnerDashboardView(
            long bookingCount,
            long paidBookingCount,
            long bagEstimate,
            long totalPaidMinor
    ) {}

    public record PartnerCustomerView(
            long id,
            String name,
            String email,
            String phone
    ) {}

    public record SupportCaseCreateRequest(
            Long customerId,
            Long bookingId,
            Long bagId,
            String category,
            String priority,
            String description,
            String dueAt
    ) {}

    public record SupportCasePatchRequest(
            Long ownerId,
            String status,
            String priority,
            String resolutionNotes
    ) {}

    public record CaseInteractionRequest(
            String channel,
            String summary,
            String followUpAt
    ) {}

    public record CaseInteractionView(
            long id,
            long caseId,
            String officerName,
            String channel,
            String summary,
            String followUpAt,
            String createdAt
    ) {}

    public record SupportCaseSummary(
            long id,
            String caseNumber,
            String category,
            String priority,
            String status,
            Long customerId,
            String customerName,
            Long bookingId,
            String bookingNumber,
            Long ownerId,
            String ownerName,
            String description,
            String dueAt,
            boolean overdue,
            String createdAt,
            String updatedAt,
            String resolvedAt
    ) {}

    public record SupportCaseDetail(
            long id,
            String caseNumber,
            String category,
            String priority,
            String status,
            Long customerId,
            String customerName,
            Long bookingId,
            String bookingNumber,
            Long ownerId,
            String ownerName,
            String description,
            String dueAt,
            boolean overdue,
            String resolutionNotes,
            String createdAt,
            String updatedAt,
            String resolvedAt,
            List<Long> bagIds,
            List<String> bagCodes,
            List<CaseInteractionView> interactions
    ) {}

    public record CxSearchHit(
            String type,
            Long id,
            String label,
            String secondary,
            String phone,
            String email,
            Long customerId,
            Long bookingId,
            String bookingNumber,
            Long bagId,
            String bagCode
    ) {}

    public record AmendmentCreateRequest(
            Long bookingId,
            String requestedChange
    ) {}

    public record AmendmentDecideRequest(
            boolean approved,
            String decisionNotes
    ) {}

    public record AmendmentRequestView(
            long id,
            long bookingId,
            String bookingNumber,
            String requestedChange,
            String status,
            String requestedBy,
            String decidedBy,
            String decisionNotes,
            String createdAt,
            String decidedAt
    ) {}
}
