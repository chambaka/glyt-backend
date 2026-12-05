package tz.co.chambaka.glyt.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
        Jwt jwt,
        Cors cors,
        Storage storage,
        Ops ops,
        Seed seed,
        Mail mail,
        Payments payments,
        GeofenceConfig geofence
) {

    @org.springframework.boot.context.properties.bind.ConstructorBinding
    public AppProperties {}

    public AppProperties(Jwt jwt, Cors cors, Storage storage, Ops ops, Seed seed, Mail mail, Payments payments) {
        this(jwt, cors, storage, ops, seed, mail, payments, null);
    }

    public record Center(Double latitude, Double longitude) {}
    public record GeofenceConfig(Center kia, Center znz, double radiusMeters, double hotelDefaultRadiusMeters,
                                 long maxAgeSeconds, java.util.Map<String, Center> hotels) {}

    public record Jwt(String secret, Duration accessTokenTtl, Duration refreshTokenTtl) {}

    public record Cors(List<String> allowedOrigins) {
        public Cors {
            if (allowedOrigins == null) {
                allowedOrigins = new ArrayList<>();
            }
        }
    }

    public record Storage(
            String type,
            String uploadDir,
            String endpoint,
            String bucket,
            String accessKey,
            String secretKey,
            String region,
            Boolean pathStyle
    ) {}

    public record Ops(
            double overweightKg,
            int uncollectedDays,
            String publicBaseUrl,
            String pickupName,
            String pickupPlace,
            String pickupHours,
            String pickupPhone,
            String pickupWhatsapp
    ) {}

    public record Seed(boolean enabled) {}

    public record Mail(boolean exposeResetToken) {}

    /**
     * Traveller service-fee PSP. Cards are the primary channel via CRDB Lipa Hapa
     * (online payment gateway). {@code CARD} maps to that gateway when not in sandbox.
     */
    public record Payments(
            boolean sandbox,
            String webhookSecret,
            String mobileMoneyCheckoutBase,
            String cardCheckoutBase,
            /** Processor label for card checkout, e.g. {@code CRDB_LIPA_HAPA}. */
            String cardProcessor,
            String crdbMerchantId,
            String crdbAccessKey,
            String crdbProfileId,
            /** CyberSource Secure Acceptance host (CRDB Lipa Hapa). */
            String crdbCheckoutUrl
    ) {}
}
