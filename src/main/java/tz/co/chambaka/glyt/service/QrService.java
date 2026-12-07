package tz.co.chambaka.glyt.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tz.co.chambaka.glyt.config.AppProperties;
import tz.co.chambaka.glyt.domain.Bag;
import tz.co.chambaka.glyt.domain.BagLabel;
import tz.co.chambaka.glyt.domain.enums.BagLabelStatus;
import tz.co.chambaka.glyt.repo.BagLabelRepository;
import tz.co.chambaka.glyt.repo.BagRepository;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.BagDetail;
import tz.co.chambaka.glyt.web.dto.GlytDtos.QrResolveResult;

import java.io.ByteArrayOutputStream;
import java.util.Optional;

@Service
public class QrService {

    private final BagRepository bags;
    private final BagQueryService queries;
    private final BagLabelRepository labels;
    private final AppProperties properties;

    public QrService(
            BagRepository bags,
            BagQueryService queries,
            BagLabelRepository labels,
            AppProperties properties
    ) {
        this.bags = bags;
        this.queries = queries;
        this.labels = labels;
        this.properties = properties;
    }

    public byte[] png(Long bagId) {
        Bag bag = bags.findById(bagId).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Bag was not found."));
        return encodePayload(BagQrLinks.lostAndFoundUrl(properties, bag.getCode()));
    }

    public BagDetail scan(String raw) {
        String code = normalize(raw);
        return queries.byCode(code);
    }

    public QrResolveResult resolve(String raw) {
        String code = normalize(raw);
        try {
            BagDetail bag = queries.byCode(code);
            return new QrResolveResult("BAG", code, bag);
        } catch (ApiException ex) {
            if (ex.status() != HttpStatus.NOT_FOUND) {
                throw ex;
            }
        }
        Optional<BagLabel> label = labels.findByCodeIgnoreCase(code);
        if (label.isPresent() && label.get().getStatus() == BagLabelStatus.UNUSED) {
            return new QrResolveResult("UNUSED_LABEL", label.get().getCode(), null);
        }
        return new QrResolveResult("UNKNOWN", code, null);
    }

    public String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Scan a GoLyt bag code.");
        }
        String code = raw.trim();
        if (code.toLowerCase().startsWith("golyt:")) {
            code = code.substring(6).trim();
        }
        String fromParam = extractNamedCode(code);
        if (fromParam != null) {
            return fromParam;
        }
        int slash = code.lastIndexOf('/');
        if ((code.startsWith("http://") || code.startsWith("https://")) && slash > 0) {
            code = code.substring(slash + 1);
            int hash = code.indexOf('#');
            if (hash >= 0) {
                code = code.substring(0, hash);
            }
            int query = code.indexOf('?');
            if (query >= 0) {
                code = code.substring(0, query);
            }
        }
        return code.trim();
    }

    /**
     * Pulls {@code bag=} or {@code code=} from a query string or hash fragment
     * (e.g. Lost &amp; Found public QR {@code .../#/lost-and-found?bag=BG-1}).
     */
    static String extractNamedCode(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String haystack = raw;
        int hash = haystack.indexOf('#');
        if (hash >= 0) {
            haystack = haystack.substring(hash + 1);
        }
        int query = haystack.indexOf('?');
        if (query >= 0) {
            haystack = haystack.substring(query + 1);
        } else if (!haystack.contains("=")) {
            int outerQuery = raw.indexOf('?');
            if (outerQuery < 0) {
                return null;
            }
            haystack = raw.substring(outerQuery + 1);
            int outerHash = haystack.indexOf('#');
            if (outerHash >= 0) {
                haystack = haystack.substring(0, outerHash);
            }
        }
        for (String part : haystack.split("&")) {
            int eq = part.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String key = part.substring(0, eq).trim();
            String value = part.substring(eq + 1).trim();
            if (("bag".equalsIgnoreCase(key) || "code".equalsIgnoreCase(key)) && !value.isBlank()) {
                return java.net.URLDecoder.decode(value, java.nio.charset.StandardCharsets.UTF_8).trim();
            }
        }
        return null;
    }

    public byte[] encodePayload(String payload) {
        try {
            BitMatrix matrix = new QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 320, 320);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", out);
            return out.toByteArray();
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "The QR code could not be created.");
        }
    }
}
