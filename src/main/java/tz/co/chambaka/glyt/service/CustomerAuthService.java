package tz.co.chambaka.glyt.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tz.co.chambaka.glyt.config.AppProperties;
import tz.co.chambaka.glyt.domain.Customer;
import tz.co.chambaka.glyt.domain.CustomerAccount;
import tz.co.chambaka.glyt.domain.CustomerPasswordResetToken;
import tz.co.chambaka.glyt.domain.CustomerRefreshToken;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.CustomerAccountRepository;
import tz.co.chambaka.glyt.repo.CustomerPasswordResetTokenRepository;
import tz.co.chambaka.glyt.repo.CustomerRefreshTokenRepository;
import tz.co.chambaka.glyt.repo.CustomerRepository;
import tz.co.chambaka.glyt.security.AuthUser;
import tz.co.chambaka.glyt.security.CurrentUser;
import tz.co.chambaka.glyt.security.JwtService;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.CustomerAuthResponse;
import tz.co.chambaka.glyt.web.dto.GlytDtos.CustomerProfileView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.CustomerRegisterRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.MessageResponse;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;

@Service
public class CustomerAuthService {

    private static final Logger log = LoggerFactory.getLogger(CustomerAuthService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String OTP_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final String GENERIC =
            "If that email is registered, a password reset code was sent.";

    private final CustomerAccountRepository accounts;
    private final CustomerRefreshTokenRepository refreshTokens;
    private final CustomerPasswordResetTokenRepository resetTokens;
    private final CustomerRepository customers;
    private final PasswordEncoder passwords;
    private final JwtService jwt;
    private final AppProperties properties;
    private final CodeGenerator codes;
    private final NotificationService notifications;

    public CustomerAuthService(
            CustomerAccountRepository accounts,
            CustomerRefreshTokenRepository refreshTokens,
            CustomerPasswordResetTokenRepository resetTokens,
            CustomerRepository customers,
            PasswordEncoder passwords,
            JwtService jwt,
            AppProperties properties,
            CodeGenerator codes,
            NotificationService notifications
    ) {
        this.accounts = accounts;
        this.refreshTokens = refreshTokens;
        this.resetTokens = resetTokens;
        this.customers = customers;
        this.passwords = passwords;
        this.jwt = jwt;
        this.properties = properties;
        this.codes = codes;
        this.notifications = notifications;
    }

    @Transactional
    public CustomerAuthResponse register(CustomerRegisterRequest request) {
        String email = Texts.required(request.email(), "Email").trim().toLowerCase();
        if (accounts.existsByEmailIgnoreCase(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "That email is already registered.");
        }
        String nationality = Texts.required(request.nationality(), "Nationality").trim().toUpperCase();
        String passport = Texts.required(request.passportNumber(), "Passport number").trim().toUpperCase();
        String fullName = Texts.required(request.fullName(), "Full name");
        String phone = Texts.required(request.phone(), "Mobile number");

        Customer customer = customers.findByPassportNumberIgnoreCaseAndNationalityIgnoreCase(passport, nationality)
                .orElseGet(() -> {
                    Customer created = new Customer();
                    created.setCustomerNumber(codes.next("customer", "CU-", 6));
                    created.setPassportNumber(passport);
                    created.setNationality(nationality);
                    return created;
                });
        if (customer.getId() != null && accounts.existsByCustomerId(customer.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "An account already exists for this passport and nationality.");
        }
        customer.setFullName(fullName);
        customer.setPhone(phone);
        customer.setEmail(email);
        customer.setNationality(nationality);
        customer.setPassportNumber(passport);
        customers.save(customer);

        CustomerAccount account = new CustomerAccount();
        account.setCustomer(customer);
        account.setEmail(email);
        account.setPhone(customer.getPhone());
        account.setFullName(customer.getFullName());
        account.setPasswordHash(passwords.encode(Texts.password(request.password(), email, customer.getFullName())));
        account.setPreferredLanguage(request.preferredLanguage() == null || request.preferredLanguage().isBlank()
                ? "en"
                : request.preferredLanguage().trim().toLowerCase());
        accounts.save(account);

        notifications.enqueue("EMAIL", account.getEmail(), "CUSTOMER_WELCOME",
                "{\"name\":\"" + escape(account.getFullName()) + "\"}");
        return issue(account);
    }

    @Transactional
    public CustomerAuthResponse login(String email, String password) {
        CustomerAccount account = accounts.findByEmailIgnoreCase(email == null ? "" : email.trim())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Email or password is not correct."));
        if (!account.isActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This account is disabled.");
        }
        if (!passwords.matches(password == null ? "" : password, account.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Email or password is not correct.");
        }
        return issue(account);
    }

    @Transactional
    public CustomerAuthResponse refresh(String rawToken) {
        CustomerRefreshToken stored = refreshTokens.findByTokenHash(hash(Texts.required(rawToken, "Refresh token")))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Sign in to continue."));
        if (stored.getRevokedAt() != null || stored.getExpiresAt().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Sign in to continue.");
        }
        CustomerAccount account = stored.getAccount();
        if (!account.isActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This account is disabled.");
        }
        stored.setRevokedAt(Instant.now());
        return issue(account);
    }

    @Transactional
    public void logout(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        refreshTokens.findByTokenHash(hash(rawToken.trim())).ifPresent(token -> token.setRevokedAt(Instant.now()));
    }

    @Transactional
    public MessageResponse forgot(String email) {
        String token = accounts.findByEmailIgnoreCase(email == null ? "" : email.trim())
                .filter(CustomerAccount::isActive)
                .map(this::issueEmailReset)
                .orElse(null);
        return new MessageResponse(GENERIC, properties.mail().exposeResetToken() ? token : null);
    }

    @Transactional
    public MessageResponse reset(String rawToken, String password) {
        CustomerPasswordResetToken stored = resetTokens
                .findByTokenHash(hash(normalizeOtp(Texts.required(rawToken, "Reset code"))))
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "This reset code is not valid."));
        if (stored.getUsedAt() != null || stored.getExpiresAt().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This reset code is not valid.");
        }
        CustomerAccount account = stored.getAccount();
        account.setPasswordHash(passwords.encode(Texts.password(password, account.getEmail(), account.getFullName())));
        account.setTokenVersion(account.getTokenVersion() + 1);
        stored.setUsedAt(Instant.now());
        refreshTokens.deleteByAccountId(account.getId());
        notifyPasswordChanged(account);
        return new MessageResponse("Password updated. Sign in with the new password.", null);
    }

    @Transactional(readOnly = true)
    public CustomerProfileView me() {
        return toProfile(requireAccount());
    }

    public CustomerAccount requireAccount() {
        AuthUser principal = CurrentUser.get();
        if (principal.role() != Role.CUSTOMER) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Customer sign-in is required for this action.");
        }
        return accounts.findById(principal.id())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Sign in to continue."));
    }

    private String issueEmailReset(CustomerAccount account) {
        resetTokens.deleteByAccountId(account.getId());
        String raw = generateOtp(5);
        CustomerPasswordResetToken token = new CustomerPasswordResetToken();
        token.setAccount(account);
        token.setTokenHash(hash(raw));
        token.setExpiresAt(Instant.now().plus(10, ChronoUnit.MINUTES));
        resetTokens.save(token);

        notifications.enqueue(
                "EMAIL",
                account.getEmail(),
                "PASSWORD_RESET",
                "{\"code\":\"" + raw + "\",\"name\":\"" + escape(account.getFullName()) + "\"}"
        );
        if (properties.mail().exposeResetToken()) {
            log.info("Customer password reset email for {} code={}", account.getEmail(), raw);
        } else {
            log.info("Customer password reset email for {}", account.getEmail());
        }
        return raw;
    }

    private void notifyPasswordChanged(CustomerAccount account) {
        String desk = properties.ops().pickupPhone();
        String hint = StringUtils.hasText(desk)
                ? "If you did not do this, contact GoLyt on " + desk + "."
                : "If you did not do this, contact GoLyt support.";
        notifications.enqueue(
                "EMAIL",
                account.getEmail(),
                "PASSWORD_CHANGED",
                "{\"name\":\"" + escape(account.getFullName()) + "\",\"hint\":\"" + escape(hint) + "\"}"
        );
    }

    private CustomerAuthResponse issue(CustomerAccount account) {
        String rawRefresh = HexFormat.of().formatHex(RANDOM.generateSeed(32));
        CustomerRefreshToken refresh = new CustomerRefreshToken();
        refresh.setAccount(account);
        refresh.setTokenHash(hash(rawRefresh));
        refresh.setExpiresAt(Instant.now().plus(properties.jwt().refreshTokenTtl()));
        refreshTokens.save(refresh);
        AuthUser principal = new AuthUser(
                account.getId(),
                account.getEmail(),
                account.getFullName(),
                Role.CUSTOMER,
                null,
                account.getTokenVersion(),
                false
        );
        return new CustomerAuthResponse(
                jwt.generate(principal),
                rawRefresh,
                jwt.ttlSeconds(),
                toProfile(account)
        );
    }

    private CustomerProfileView toProfile(CustomerAccount account) {
        Long customerId = account.getCustomer() == null ? null : account.getCustomer().getId();
        return new CustomerProfileView(
                account.getId(),
                customerId,
                account.getFullName(),
                account.getEmail(),
                account.getPhone(),
                account.getPreferredLanguage(),
                account.isActive()
        );
    }

    private static String hash(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String generateOtp(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(OTP_ALPHABET.charAt(RANDOM.nextInt(OTP_ALPHABET.length())));
        }
        return sb.toString();
    }

    private static String normalizeOtp(String raw) {
        return raw.trim().toUpperCase().replaceAll("[^A-Z0-9]", "");
    }

    private static String escape(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
