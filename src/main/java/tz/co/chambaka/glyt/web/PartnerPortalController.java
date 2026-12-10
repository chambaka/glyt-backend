package tz.co.chambaka.glyt.web;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import tz.co.chambaka.glyt.service.PartnerAuthService;
import tz.co.chambaka.glyt.service.PartnerService;
import tz.co.chambaka.glyt.service.PartnerService.PartnerBookingRequestAdapter;
import tz.co.chambaka.glyt.service.PhotoService.StoredFile;
import tz.co.chambaka.glyt.web.dto.GlytDtos.BookingView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.ForgotRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.LoginRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.MessageResponse;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerAuthResponse;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerBookingRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerCustomerView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerDashboardView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerProfileUpdateRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerRegisterRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PaymentView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.ResetRequest;

import java.util.List;

@RestController
@RequestMapping("/api/v1/partner-portal")
public class PartnerPortalController {

    private final PartnerAuthService auth;
    private final PartnerService partners;

    public PartnerPortalController(PartnerAuthService auth, PartnerService partners) {
        this.auth = auth;
        this.partners = partners;
    }

    @PostMapping("/register")
    public PartnerView register(@RequestBody PartnerRegisterRequest request) {
        return partners.register(request);
    }

    @PostMapping("/login")
    public PartnerAuthResponse login(@RequestBody LoginRequest request) {
        return auth.login(request.email(), request.password());
    }

    @PostMapping("/forgot-password")
    public MessageResponse forgot(@RequestBody ForgotRequest request) {
        return auth.forgot(request.email());
    }

    @PostMapping("/reset-password")
    public MessageResponse reset(@RequestBody ResetRequest request) {
        return auth.reset(request.token(), request.password());
    }

    @GetMapping("/me")
    public PartnerView me() {
        return auth.me();
    }

    @PutMapping("/me")
    public PartnerView updateMe(@RequestBody PartnerProfileUpdateRequest request) {
        return partners.updateProfile(request);
    }

    @PostMapping(value = "/me/licence", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public PartnerView uploadLicence(@RequestPart("file") MultipartFile file) {
        return partners.uploadLicence(file);
    }

    @GetMapping("/me/licence/file")
    public ResponseEntity<byte[]> downloadOwnLicence() {
        PartnerView view = auth.me();
        StoredFile file = partners.loadOwnLicence();
        String filename = view.licenceFileName() == null || view.licenceFileName().isBlank()
                ? "licence"
                : view.licenceFileName();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename.replace("\"", "") + "\"")
                .contentType(MediaType.parseMediaType(file.contentType()))
                .body(file.bytes());
    }

    @GetMapping("/dashboard")
    public PartnerDashboardView dashboard() {
        return partners.dashboard();
    }

    @GetMapping("/bookings")
    public List<BookingView> bookings() {
        return partners.myBookings();
    }

    @PostMapping("/bookings")
    public BookingView createBooking(@RequestBody PartnerBookingRequest request) {
        return partners.createBooking(PartnerBookingRequestAdapter.from(request));
    }

    @GetMapping("/customers")
    public List<PartnerCustomerView> customers() {
        return partners.myCustomers();
    }

    @GetMapping("/payments")
    public List<PaymentView> payments() {
        return partners.myPayments();
    }
}
