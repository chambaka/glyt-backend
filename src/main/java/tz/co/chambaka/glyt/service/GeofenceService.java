package tz.co.chambaka.glyt.service;

import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tz.co.chambaka.glyt.config.AppProperties;
import tz.co.chambaka.glyt.config.AppProperties.Center;
import tz.co.chambaka.glyt.config.AppProperties.GeofenceConfig;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.LocationFix;

@Service
public class GeofenceService {
    public record GeofenceZone(String name, Center center, double radiusMeters) {}
    public record Result(LocationFix fix, boolean valid, String note) {}

    private final GeofenceConfig config;

    public GeofenceService(AppProperties properties) {
        this.config = properties.geofence();
    }

    public GeofenceZone kia() { return new GeofenceZone("KIA", config.kia(), config.radiusMeters()); }
    public GeofenceZone znz() { return new GeofenceZone("ZNZ", config.znz(), config.radiusMeters()); }
    public GeofenceZone hotel(String name) {
        Center center = config.hotels() == null || name == null ? null : config.hotels().entrySet().stream()
                .filter(e -> e.getKey().equalsIgnoreCase(name.trim())).map(e -> e.getValue()).findFirst().orElse(null);
        return new GeofenceZone("Hotel: " + name, center, config.hotelDefaultRadiusMeters());
    }

    // A failed attempt can occur anywhere. Still check the integrity and age of a supplied fix.
    public Result validateAttempt(LocationFix fix) {
        String issue = fixIssue(fix);
        if (issue != null) throw new ApiException(HttpStatus.BAD_REQUEST, issue);
        return new Result(fix, true, "Failure location recorded; no perimeter required");
    }

    public Result validate(LocationFix fix, GeofenceZone zone) {
        return validate(fix, zone, null);
    }

    public Result validate(LocationFix fix, GeofenceZone zone, Role actorRole) {
        String issue = fixIssue(fix);
        if (issue == null) {
            if (zone.center() == null || !coordinates(zone.center().latitude(), zone.center().longitude())
                    || !(zone.radiusMeters() > 0) || !Double.isFinite(zone.radiusMeters())) {
                issue = "No geofence configured for " + zone.name();
            } else {
                double distance = distanceMeters(fix.latitude(), fix.longitude(), zone.center());
                if (distance > zone.radiusMeters()) issue = "Outside " + zone.name() + " geofence";
                else if (fix.accuracyMeters() != null && fix.accuracyMeters() > zone.radiusMeters())
                    issue = "Location accuracy is too low for " + zone.name();
            }
        }
        if (issue == null) return new Result(fix, true, "Inside " + zone.name());
        if (actorRole == Role.ADMIN && fix != null && fix.overrideReason() != null && !fix.overrideReason().isBlank()) {
            return new Result(fix, false, issue + "; admin override: " + fix.overrideReason().trim());
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, issue);
    }

    private String fixIssue(LocationFix fix) {
        if (fix == null || !coordinates(fix.latitude(), fix.longitude()) || fix.capturedAt() == null)
            return "A location with valid latitude, longitude and capture time is required";
        if (fix.accuracyMeters() != null && (!Double.isFinite(fix.accuracyMeters()) || fix.accuracyMeters() < 0))
            return "Location accuracy must be non-negative";
        Instant now = Instant.now();
        if (fix.capturedAt().isAfter(now) || fix.capturedAt().isBefore(now.minusSeconds(config.maxAgeSeconds())))
            return "Location is stale or in the future";
        return null;
    }

    private boolean coordinates(Double lat, Double lon) {
        return lat != null && lon != null && Math.abs(lat) <= 90 && Math.abs(lon) <= 180;
    }

    private double distanceMeters(double lat, double lon, Center center) {
        double dLat = Math.toRadians(center.latitude() - lat);
        double dLon = Math.toRadians(center.longitude() - lon);
        double a = Math.pow(Math.sin(dLat / 2), 2) + Math.cos(Math.toRadians(lat))
                * Math.cos(Math.toRadians(center.latitude())) * Math.pow(Math.sin(dLon / 2), 2);
        return 12_742_000 * Math.asin(Math.sqrt(Math.min(1, a)));
    }
}
