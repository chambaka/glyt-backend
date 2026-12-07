package tz.co.chambaka.glyt.web;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tz.co.chambaka.glyt.domain.enums.FlightCorridor;
import tz.co.chambaka.glyt.service.KnownFlightService;
import tz.co.chambaka.glyt.service.KnownHotelService;
import tz.co.chambaka.glyt.service.KnownTourOperatorService;
import tz.co.chambaka.glyt.service.LostAndFoundService;
import tz.co.chambaka.glyt.service.PublicTrackService;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownFlightView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownHotelView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownTourOperatorView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.LostAndFoundRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.LostAndFoundResponse;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PublicTrack;
import tz.co.chambaka.glyt.web.dto.GlytDtos.TimelineStep;

import java.util.List;
import java.util.Locale;

@RestController
public class PublicController {

    private final PublicTrackService tracking;
    private final KnownFlightService flights;
    private final KnownHotelService hotels;
    private final KnownTourOperatorService tourOperators;
    private final LostAndFoundService lostAndFound;

    public PublicController(
            PublicTrackService tracking,
            KnownFlightService flights,
            KnownHotelService hotels,
            KnownTourOperatorService tourOperators,
            LostAndFoundService lostAndFound
    ) {
        this.tracking = tracking;
        this.flights = flights;
        this.hotels = hotels;
        this.tourOperators = tourOperators;
        this.lostAndFound = lostAndFound;
    }

    @GetMapping("/api/v1/public/track/{code}/{token}")
    public PublicTrack track(@PathVariable String code, @PathVariable String token) {
        return tracking.track(code, token);
    }

    @GetMapping("/api/v1/public/flights")
    public List<KnownFlightView> flights(@RequestParam String corridor) {
        FlightCorridor value;
        try {
            value = FlightCorridor.valueOf(corridor.trim().toUpperCase(Locale.ROOT));
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Corridor must be INTERNATIONAL_ARRIVAL or ZNZ.");
        }
        return flights.listPublic(value);
    }

    @GetMapping("/api/v1/public/hotels")
    public List<KnownHotelView> hotels() {
        return hotels.listPublic();
    }

    @GetMapping("/api/v1/public/tour-operators")
    public List<KnownTourOperatorView> tourOperators() {
        return tourOperators.listPublic();
    }

    @PostMapping("/api/v1/public/lost-and-found")
    public LostAndFoundResponse submitLostAndFound(@RequestBody LostAndFoundRequest request, HttpServletRequest http) {
        return lostAndFound.submit(request, clientIp(http));
    }

    private static String clientIp(HttpServletRequest http) {
        if (http == null) {
            return null;
        }
        String forwarded = http.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return http.getRemoteAddr();
    }

    @GetMapping(value = "/track/{code}/{token}", produces = MediaType.TEXT_HTML_VALUE)
    public String page(@PathVariable String code, @PathVariable String token) {
        try {
            return render(tracking.track(code, token));
        } catch (ApiException ex) {
            return renderMissing();
        }
    }

    private String render(PublicTrack track) {
        StringBuilder steps = new StringBuilder();
        for (TimelineStep step : track.timeline()) {
            steps.append("<li class=\"")
                    .append(step.done() ? "done" : "wait")
                    .append("\"><span>")
                    .append(step.done() ? "✓" : "○")
                    .append("</span>")
                    .append(escape(step.label()))
                    .append("</li>");
        }
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="utf-8"/>
                  <meta name="viewport" content="width=device-width, initial-scale=1"/>
                  <title>GoLyt · %s</title>
                  <style>
                    :root { --navy:#071C37; --blue:#638DB5; --bg:#F7FAFC; --ink:#334155; --line:#E2E8F0; --ok:#16A34A; }
                    * { box-sizing: border-box; }
                    body { margin:0; font-family: "Segoe UI", sans-serif; background:var(--bg); color:var(--ink); }
                    header { background:var(--navy); color:white; padding:28px 20px 32px; text-align:center; }
                    header img { height:54px; background:white; border-radius:10px; padding:6px 10px; }
                    main { max-width:520px; margin:-18px auto 40px; padding:0 16px; }
                    .card { background:white; border:1px solid var(--line); border-radius:16px; padding:20px; margin-bottom:14px; }
                    h1 { margin:0 0 6px; color:var(--navy); font-size:28px; letter-spacing:.04em; }
                    .status { color:var(--blue); font-size:18px; font-weight:650; }
                    .muted { color:#64748b; font-size:13px; }
                    ol { list-style:none; margin:0; padding:0; }
                    li { display:flex; gap:10px; padding:8px 0; border-bottom:1px solid var(--line); }
                    li span { width:22px; color:#94a3b8; font-weight:700; }
                    li.done span { color:var(--ok); }
                    a { color:var(--blue); }
                  </style>
                </head>
                <body>
                  <header>
                    <img src="/brand/logo.jpg" alt="GoLyt"/>
                    <p>Safari travel-light · Hotel delivery</p>
                  </header>
                  <main>
                    <section class="card">
                      <h1>%s</h1>
                      <p class="status">%s</p>
                      <p class="muted">Last updated %s</p>
                    </section>
                    <section class="card">
                      <ol>%s</ol>
                    </section>
                    <section class="card">
                      <strong style="color:var(--navy)">Hotel delivery</strong>
                      <p>%s<br/>%s<br/>%s</p>
                      <p><a href="tel:%s">%s</a></p>
                    </section>
                  </main>
                </body>
                </html>
                """.formatted(
                escape(track.bagCode()),
                escape(track.bagCode()),
                escape(track.status()),
                escape(track.lastUpdated()),
                steps,
                escape(track.pickup().name()),
                escape(track.pickup().place()),
                escape(track.pickup().hours()),
                escape(track.pickup().phone()),
                escape(track.pickup().phone())
        );
    }

    private String renderMissing() {
        return """
                <!DOCTYPE html>
                <html lang="en"><head><meta charset="utf-8"/><meta name="viewport" content="width=device-width, initial-scale=1"/>
                <title>GoLyt</title>
                <style>body{font-family:sans-serif;background:#F7FAFC;color:#334155;display:grid;place-items:center;min-height:100vh;margin:0}
                .card{background:white;border:1px solid #E2E8F0;border-radius:16px;padding:28px;max-width:420px} h1{color:#071C37}</style>
                </head><body><div class="card"><h1>Link not valid</h1><p>This tracking link is not valid. Ask GoLyt to send it again.</p></div></body></html>
                """;
    }

    private String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
