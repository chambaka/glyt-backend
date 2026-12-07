package tz.co.chambaka.glyt.web;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.domain.enums.FlightCorridor;
import tz.co.chambaka.glyt.service.AirlineService;
import tz.co.chambaka.glyt.service.CommandCentreService;
import tz.co.chambaka.glyt.service.DashboardService;
import tz.co.chambaka.glyt.service.ExceptionService;
import tz.co.chambaka.glyt.service.UniversalSearchService;
import tz.co.chambaka.glyt.service.KnownFlightService;
import tz.co.chambaka.glyt.service.KnownHotelService;
import tz.co.chambaka.glyt.service.KnownTourOperatorService;
import tz.co.chambaka.glyt.service.NotificationService;
import tz.co.chambaka.glyt.service.PortalDepthService;
import tz.co.chambaka.glyt.service.PricingSettingsService;
import tz.co.chambaka.glyt.service.ReportService;
import tz.co.chambaka.glyt.service.StaffContext;
import tz.co.chambaka.glyt.service.StorageService;
import tz.co.chambaka.glyt.service.UserAdminService;
import tz.co.chambaka.glyt.web.dto.GlytDtos.AirlineView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.AirlineWrite;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownFlightEnsure;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownFlightView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownFlightWrite;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownHotelEnsure;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownHotelView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownHotelWrite;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownTourOperatorEnsure;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownTourOperatorView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownTourOperatorWrite;
import tz.co.chambaka.glyt.web.dto.GlytDtos.AuditView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.CommandCentreView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.DashboardView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.SearchResults;
import tz.co.chambaka.glyt.web.dto.GlytDtos.ExceptionRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.ExceptionUpdateRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.ExceptionView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.LocationView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.MessageResponse;
import tz.co.chambaka.glyt.web.dto.GlytDtos.LocationWrite;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PricingConfigView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PricingConfigWrite;
import tz.co.chambaka.glyt.web.dto.GlytDtos.ReportsAnalyticsView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.ResolveRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.StorageAdminView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.StorageSlot;
import tz.co.chambaka.glyt.web.dto.GlytDtos.StorageWrite;
import tz.co.chambaka.glyt.web.dto.GlytDtos.SupportAdminView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.SupportAssignRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.SupportResolveRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.UserView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.UserWrite;
import tz.co.chambaka.glyt.web.dto.GlytDtos.WorkloadView;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class OpsController {

    private final DashboardService dashboard;
    private final CommandCentreService commandCentre;
    private final UniversalSearchService search;
    private final StorageService storage;
    private final ExceptionService exceptions;
    private final ReportService reports;
    private final UserAdminService users;
    private final StaffContext staff;
    private final NotificationService notifications;
    private final PortalDepthService portal;
    private final AirlineService airlines;
    private final KnownFlightService flights;
    private final KnownHotelService hotels;
    private final KnownTourOperatorService tourOperators;
    private final PricingSettingsService pricing;

    public OpsController(
            DashboardService dashboard,
            CommandCentreService commandCentre,
            UniversalSearchService search,
            StorageService storage,
            ExceptionService exceptions,
            ReportService reports,
            UserAdminService users,
            StaffContext staff,
            NotificationService notifications,
            PortalDepthService portal,
            AirlineService airlines,
            KnownFlightService flights,
            KnownHotelService hotels,
            KnownTourOperatorService tourOperators,
            PricingSettingsService pricing
    ) {
        this.dashboard = dashboard;
        this.commandCentre = commandCentre;
        this.search = search;
        this.storage = storage;
        this.exceptions = exceptions;
        this.reports = reports;
        this.users = users;
        this.staff = staff;
        this.notifications = notifications;
        this.portal = portal;
        this.airlines = airlines;
        this.flights = flights;
        this.hotels = hotels;
        this.tourOperators = tourOperators;
        this.pricing = pricing;
    }

    @GetMapping("/dashboard")
    public DashboardView dashboard() {
        staff.requireStaff();
        return dashboard.load();
    }

    @GetMapping("/command-centre")
    public CommandCentreView commandCentre(
            @RequestParam(required = false, defaultValue = "TODAY") String period,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String route,
            @RequestParam(required = false) Long partnerId
    ) {
        return commandCentre.load(period, from, to, route, partnerId);
    }

    @GetMapping("/search")
    public SearchResults search(@RequestParam String q) {
        return search.search(q);
    }

    @GetMapping("/workload")
    public WorkloadView workload() {
        return portal.workload();
    }

    @GetMapping("/storage")
    public List<StorageSlot> storage() {
        staff.requireStaff();
        return storage.board();
    }

    @GetMapping("/facilities/locations")
    public List<LocationView> locations() {
        return portal.listLocations();
    }

    @PostMapping("/facilities/locations")
    public LocationView createLocation(@RequestBody LocationWrite request) {
        return portal.createLocation(request);
    }

    @PatchMapping("/facilities/locations/{id}")
    public LocationView updateLocation(@PathVariable Long id, @RequestBody LocationWrite request) {
        return portal.updateLocation(id, request);
    }

    @DeleteMapping("/facilities/locations/{id}")
    public MessageResponse deleteLocation(@PathVariable Long id) {
        portal.deleteLocation(id);
        return new MessageResponse("Facility deleted.", null);
    }

    @GetMapping("/facilities/storage")
    public List<StorageAdminView> storageAdmin() {
        return portal.listStorage();
    }

    @PostMapping("/facilities/storage")
    public StorageAdminView createStorage(@RequestBody StorageWrite request) {
        return portal.createStorage(request);
    }

    @PatchMapping("/facilities/storage/{id}")
    public StorageAdminView updateStorage(@PathVariable Long id, @RequestBody StorageWrite request) {
        return portal.updateStorage(id, request);
    }

    @DeleteMapping("/facilities/storage/{id}")
    public MessageResponse deleteStorage(@PathVariable Long id) {
        portal.deleteStorage(id);
        return new MessageResponse("Storage slot deleted.", null);
    }

    @GetMapping("/config/pricing")
    public PricingConfigView getPricing() {
        return pricing.getConfig();
    }

    @PatchMapping("/config/pricing")
    public PricingConfigView updatePricing(@RequestBody PricingConfigWrite request) {
        return pricing.updateConfig(request);
    }

    @GetMapping("/config/airlines")
    public List<AirlineView> listAirlines(@RequestParam(required = false) Boolean active) {
        return airlines.list(active);
    }

    @PostMapping("/config/airlines")
    public AirlineView createAirline(@RequestBody AirlineWrite request) {
        return airlines.create(request);
    }

    @PatchMapping("/config/airlines/{id}")
    public AirlineView updateAirline(@PathVariable Long id, @RequestBody AirlineWrite request) {
        return airlines.update(id, request);
    }

    @DeleteMapping("/config/airlines/{id}")
    public MessageResponse deleteAirline(@PathVariable Long id) {
        airlines.delete(id);
        return new MessageResponse("Airline deleted.", null);
    }

    @GetMapping("/config/flights")
    public List<KnownFlightView> listFlights(
            @RequestParam(required = false) String corridor,
            @RequestParam(required = false) Boolean active
    ) {
        FlightCorridor value = null;
        if (corridor != null && !corridor.isBlank()) {
            try {
                value = FlightCorridor.valueOf(corridor.trim().toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Corridor must be INTERNATIONAL_ARRIVAL or ZNZ.");
            }
        }
        return flights.list(value, active);
    }

    @PostMapping("/config/flights")
    public KnownFlightView createFlight(@RequestBody KnownFlightWrite request) {
        return flights.create(request);
    }

    @PatchMapping("/config/flights/{id}")
    public KnownFlightView updateFlight(@PathVariable Long id, @RequestBody KnownFlightWrite request) {
        return flights.update(id, request);
    }

    @DeleteMapping("/config/flights/{id}")
    public MessageResponse deleteFlight(@PathVariable Long id) {
        flights.delete(id);
        return new MessageResponse("Flight deleted.", null);
    }

    /** Create-or-return a known flight (customers and staff). */
    @PostMapping("/flights")
    public KnownFlightView ensureFlight(@RequestBody KnownFlightEnsure request) {
        return flights.ensure(request);
    }

    @GetMapping("/config/hotels")
    public List<KnownHotelView> listHotels(@RequestParam(required = false) Boolean active) {
        return hotels.list(active);
    }

    @PostMapping("/config/hotels")
    public KnownHotelView createHotel(@RequestBody KnownHotelWrite request) {
        return hotels.create(request);
    }

    @PatchMapping("/config/hotels/{id}")
    public KnownHotelView updateHotel(@PathVariable Long id, @RequestBody KnownHotelWrite request) {
        return hotels.update(id, request);
    }

    @DeleteMapping("/config/hotels/{id}")
    public MessageResponse deleteHotel(@PathVariable Long id) {
        hotels.delete(id);
        return new MessageResponse("Hotel deleted.", null);
    }

    /** Create-or-return a known hotel (customers and staff). */
    @PostMapping("/hotels")
    public KnownHotelView ensureHotel(@RequestBody KnownHotelEnsure request) {
        return hotels.ensure(request);
    }

    @GetMapping("/config/tour-operators")
    public List<KnownTourOperatorView> listTourOperators(@RequestParam(required = false) Boolean active) {
        return tourOperators.list(active);
    }

    @PostMapping("/config/tour-operators")
    public KnownTourOperatorView createTourOperator(@RequestBody KnownTourOperatorWrite request) {
        return tourOperators.create(request);
    }

    @PatchMapping("/config/tour-operators/{id}")
    public KnownTourOperatorView updateTourOperator(
            @PathVariable Long id,
            @RequestBody KnownTourOperatorWrite request
    ) {
        return tourOperators.update(id, request);
    }

    @DeleteMapping("/config/tour-operators/{id}")
    public MessageResponse deleteTourOperator(@PathVariable Long id) {
        tourOperators.delete(id);
        return new MessageResponse("Tour operator deleted.", null);
    }

    /** Create-or-return a known tour operator (customers and staff). */
    @PostMapping("/tour-operators")
    public KnownTourOperatorView ensureTourOperator(@RequestBody KnownTourOperatorEnsure request) {
        return tourOperators.ensure(request);
    }

    @GetMapping("/support/inbox")
    public List<SupportAdminView> supportInbox(@RequestParam(required = false) String status) {
        return portal.listSupport(status);
    }

    @PostMapping("/support/inbox/{id}/assign")
    public SupportAdminView assignSupport(@PathVariable Long id, @RequestBody SupportAssignRequest request) {
        return portal.assignSupport(id, request);
    }

    @PostMapping("/support/inbox/{id}/resolve")
    public SupportAdminView resolveSupport(@PathVariable Long id, @RequestBody SupportResolveRequest request) {
        return portal.resolveSupport(id, request);
    }

    @GetMapping("/audits")
    public List<AuditView> audits(@RequestParam(required = false, defaultValue = "100") int limit) {
        return portal.listAudits(limit);
    }

    @GetMapping("/exceptions")
    public List<ExceptionView> exceptions(@RequestParam(required = false) String status) {
        staff.requireStaff();
        return exceptions.list(status);
    }

    @PostMapping("/exceptions")
    public ExceptionView raise(@RequestBody ExceptionRequest request) {
        staff.requireStaff();
        return exceptions.raise(request);
    }

    @PatchMapping("/exceptions/{id}")
    public ExceptionView updateException(@PathVariable Long id, @RequestBody ExceptionUpdateRequest request) {
        staff.requireStaff();
        return exceptions.update(id, request);
    }

    @PostMapping("/exceptions/{id}/resolve")
    public ExceptionView resolve(@PathVariable Long id, @RequestBody ResolveRequest request) {
        staff.requireStaff();
        return exceptions.resolve(id, request.notes());
    }

    @GetMapping("/analytics/overview")
    public ReportsAnalyticsView analyticsOverview(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to
    ) {
        staff.requireStaff();
        return reports.analytics(from, to);
    }

    @GetMapping("/reports/{type}")
    public ResponseEntity<byte[]> report(
            @PathVariable String type,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String airline
    ) {
        staff.requireStaff();
        byte[] body = reports.csv(type, from, to, status, airline).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + type + ".csv")
                .contentType(new MediaType("text", "csv"))
                .body(body);
    }

    @GetMapping("/users")
    public List<UserView> users() {
        staff.requireStaff();
        return users.list();
    }

    @PostMapping("/users")
    public UserView createUser(@RequestBody UserWrite request) {
        staff.requireStaff();
        return users.create(request);
    }

    @PatchMapping("/users/{id}")
    public UserView updateUser(@PathVariable Long id, @RequestBody UserWrite request) {
        staff.requireStaff();
        return users.update(id, request);
    }

    @DeleteMapping("/users/{id}")
    public MessageResponse deleteUser(@PathVariable Long id) {
        staff.requireStaff();
        users.delete(id);
        return new MessageResponse("User deleted.", null);
    }

    @PostMapping("/notifications/process")
    public Map<String, Object> processNotifications() {
        staff.require(Role.ADMIN);
        int processed = notifications.processPending(50);
        return Map.of("processed", processed);
    }
}
