package tz.co.chambaka.glyt.service;

import tz.co.chambaka.glyt.config.AppProperties;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Shared QR payloads for bag stickers (pre-print and registered bags). */
public final class BagQrLinks {

    private BagQrLinks() {}

    public static String lostAndFoundUrl(AppProperties properties, String bagCode) {
        String base = "";
        if (properties != null && properties.ops() != null && properties.ops().publicBaseUrl() != null) {
            base = properties.ops().publicBaseUrl().replaceAll("/$", "");
        }
        return base + "/#/lost-and-found?bag=" + URLEncoder.encode(bagCode, StandardCharsets.UTF_8);
    }
}
