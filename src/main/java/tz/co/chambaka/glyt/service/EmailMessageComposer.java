package tz.co.chambaka.glyt.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Turns outbox {@code templateCode} + JSON payload into a subject/body for
 * chambaka-notification-service EMAIL delivery.
 */
@Component
public class EmailMessageComposer {

    public record ComposedEmail(String subject, String body, String tag) {}

    private final ObjectMapper json;

    public EmailMessageComposer(ObjectMapper json) {
        this.json = json;
    }

    public ComposedEmail compose(String templateCode, String payloadJson) {
        String code = templateCode == null ? "" : templateCode.trim().toUpperCase();
        JsonNode payload = parse(payloadJson);
        return switch (code) {
            case "PASSWORD_RESET" -> new ComposedEmail(
                    "GoLyt password reset code",
                    "Hello " + text(payload, "name", "there") + ",\n\n"
                            + "Your GoLyt password reset code is: " + text(payload, "code", "") + "\n\n"
                            + "It expires in 10 minutes. If you did not request this, you can ignore this email.\n\n"
                            + "— GoLyt",
                    "GOLYT_PASSWORD_RESET"
            );
            case "PASSWORD_CHANGED" -> new ComposedEmail(
                    "GoLyt password changed",
                    "Hello " + text(payload, "name", "there") + ",\n\n"
                            + "Your GoLyt password was changed successfully.\n"
                            + text(payload, "hint", "If you did not do this, contact GoLyt support.") + "\n\n"
                            + "— GoLyt",
                    "GOLYT_PASSWORD_CHANGED"
            );
            case "CUSTOMER_WELCOME" -> new ComposedEmail(
                    "Welcome to GoLyt",
                    "Hello " + text(payload, "name", "there") + ",\n\n"
                            + "Your GoLyt traveller account is ready. You can book luggage transfer, pay online, "
                            + "and track bags from Kilimanjaro to your Zanzibar hotel.\n\n"
                            + "— GoLyt",
                    "GOLYT_CUSTOMER_WELCOME"
            );
            case "PARTNER_WELCOME" -> new ComposedEmail(
                    "Welcome to GoLyt Business Partners",
                    partnerWelcomeHtml(payload),
                    "GOLYT_PARTNER_WELCOME"
            );
            case "PARTNER_ACTIVATED" -> new ComposedEmail(
                    "Your GoLyt partner account is activated",
                    partnerActivatedHtml(payload),
                    "GOLYT_PARTNER_ACTIVATED"
            );
            case "BOOKING_CREATED" -> new ComposedEmail(
                    "GoLyt booking " + text(payload, "bookingNumber", ""),
                    "Your booking " + text(payload, "bookingNumber", "") + " was created.\n\n"
                            + "Complete payment if it is still awaiting payment, then bring your bags to the GoLyt desk at KIA.\n\n"
                            + "— GoLyt",
                    "GOLYT_BOOKING_CREATED"
            );
            case "BOOKING_CANCELLED" -> new ComposedEmail(
                    "GoLyt booking cancelled " + text(payload, "bookingNumber", ""),
                    "Booking " + text(payload, "bookingNumber", "") + " has been cancelled.\n\n"
                            + "If you still need the transfer, create a new booking on the GoLyt website.\n\n"
                            + "— GoLyt",
                    "GOLYT_BOOKING_CANCELLED"
            );
            case "SUPPORT_TICKET_CREATED" -> new ComposedEmail(
                    "GoLyt support ticket #" + text(payload, "ticketId", ""),
                    "We received your support request (ticket #" + text(payload, "ticketId", "") + ").\n\n"
                            + "A GoLyt CX officer will follow up. You can review open tickets on the Support page while signed in.\n\n"
                            + "— GoLyt",
                    "GOLYT_SUPPORT_TICKET"
            );
            case "LOST_AND_FOUND_SUBMITTED" -> new ComposedEmail(
                    "GoLyt Lost & Found " + text(payload, "caseNumber", ""),
                    "A Lost & Found report was submitted.\n\n"
                            + "Case: " + text(payload, "caseNumber", "") + "\n"
                            + "Path: " + text(payload, "path", "") + "\n"
                            + "Reporter: " + text(payload, "fullName", "") + "\n"
                            + "Email: " + text(payload, "email", "") + "\n"
                            + "Phone: " + text(payload, "phone", "") + "\n"
                            + "Priority: " + text(payload, "priority", "") + "\n"
                            + "Bag matched: " + text(payload, "bagMatched", "false") + "\n\n"
                            + "Open the case in the GoLyt CX desk.\n\n"
                            + "— GoLyt",
                    "GOLYT_LOST_AND_FOUND"
            );
            case "PAYMENT_RECEIPT" -> new ComposedEmail(
                    "GoLyt payment receipt " + text(payload, "receiptNumber", ""),
                    "Payment received.\n\n"
                            + "Receipt: " + text(payload, "receiptNumber", "") + "\n"
                            + "Payment id: " + text(payload, "paymentId", "") + "\n\n"
                            + "This is your GoLyt service-fee confirmation.\n\n"
                            + "— GoLyt",
                    "GOLYT_PAYMENT_RECEIPT"
            );
            case "PARTNER_PAYMENT_RECEIPT" -> new ComposedEmail(
                    "GoLyt partner payment " + text(payload, "bookingNumber", ""),
                    "Partner payment received for booking " + text(payload, "bookingNumber", "") + ".\n\n"
                            + "Receipt: " + text(payload, "receiptNumber", "") + "\n"
                            + "Payment id: " + text(payload, "paymentId", "") + "\n\n"
                            + "— GoLyt",
                    "GOLYT_PARTNER_PAYMENT_RECEIPT"
            );
            case "PAYMENT_REFUNDED" -> new ComposedEmail(
                    "GoLyt payment refund",
                    "A refund was submitted for payment #" + text(payload, "paymentId", "") + ".\n\n"
                            + "Amount (minor units): " + text(payload, "amountMinor", "") + "\n\n"
                            + "— GoLyt",
                    "GOLYT_PAYMENT_REFUNDED"
            );
            case "BAG_READY" -> new ComposedEmail(
                    "GoLyt bag ready " + text(payload, "bagCode", ""),
                    "Bag " + text(payload, "bagCode", "") + " is ready for collection.\n\n"
                            + trackLine(payload)
                            + "— GoLyt",
                    "GOLYT_BAG_READY"
            );
            case "BAG_COLLECTED" -> new ComposedEmail(
                    "GoLyt bag collected " + text(payload, "bagCode", ""),
                    "Bag " + text(payload, "bagCode", "") + " was collected.\n\n— GoLyt",
                    "GOLYT_BAG_COLLECTED"
            );
            case "BAG_DELIVERED_HOTEL" -> new ComposedEmail(
                    "GoLyt bag delivered " + text(payload, "bagCode", ""),
                    "Bag " + text(payload, "bagCode", "") + " was delivered to "
                            + text(payload, "hotel", "your hotel") + ".\n\n"
                            + trackLine(payload)
                            + "— GoLyt",
                    "GOLYT_BAG_DELIVERED_HOTEL"
            );
            case "SHIPMENT_SUBMITTED" -> new ComposedEmail(
                    "GoLyt shipment submitted " + text(payload, "shipmentCode", ""),
                    "Shipment " + text(payload, "shipmentCode", "") + " was submitted for cargo payment.\n\n"
                            + "Bags: " + text(payload, "bagCount", "") + "\n"
                            + "Weight (kg): " + text(payload, "totalWeightKg", "") + "\n\n"
                            + "— GoLyt",
                    "GOLYT_SHIPMENT_SUBMITTED"
            );
            case "SHIPMENT_PAYMENT_COMPLETED" -> new ComposedEmail(
                    "GoLyt shipment payment completed " + text(payload, "shipmentCode", ""),
                    "Shipment " + text(payload, "shipmentCode", "")
                            + " cargo payment is complete. KIA may proceed with airline handover.\n\n— GoLyt",
                    "GOLYT_SHIPMENT_PAYMENT_COMPLETED"
            );
            case "SHIPMENT_TOTALS_CHANGED" -> new ComposedEmail(
                    "GoLyt shipment totals changed " + text(payload, "shipmentCode", ""),
                    "Shipment " + text(payload, "shipmentCode", "") + " totals changed.\n\n"
                            + "Bags: " + text(payload, "previousBagCount", "") + " → " + text(payload, "bagCount", "") + "\n"
                            + "Weight (kg): " + text(payload, "previousTotalWeightKg", "") + " → "
                            + text(payload, "totalWeightKg", "") + "\n\n"
                            + "Re-check cargo documents if needed.\n\n— GoLyt",
                    "GOLYT_SHIPMENT_TOTALS_CHANGED"
            );
            default -> new ComposedEmail(
                    "GoLyt notification " + (StringUtils.hasText(code) ? code : "update"),
                    "GoLyt notification (" + code + ").\n\n"
                            + (StringUtils.hasText(payloadJson) ? payloadJson : "{}") + "\n\n— GoLyt",
                    "GOLYT_" + (StringUtils.hasText(code) ? code : "GENERIC")
            );
        };
    }

    private static String trackLine(JsonNode payload) {
        String url = text(payload, "trackUrl", "");
        return StringUtils.hasText(url) ? "Track: " + url + "\n\n" : "";
    }

    private static String partnerWelcomeHtml(JsonNode payload) {
        String name = htmlEscape(text(payload, "name", "there"));
        String legalName = htmlEscape(text(payload, "legalName", "your business"));
        String portalUrl = text(payload, "portalUrl", "");
        String supportHint = htmlEscape(text(payload, "supportHint", ""));
        String intro = "<p style=\"margin:0 0 16px;font-size:16px;line-height:1.5;color:#4A6075;\">Hello "
                + name + ",</p>"
                + "<p style=\"margin:0 0 16px;font-size:16px;line-height:1.5;color:#4A6075;\">"
                + "Thank you for registering <strong style=\"color:#062B4F;\">" + legalName
                + "</strong> with GoLyt Business Partners.</p>"
                + "<p style=\"margin:0 0 16px;font-size:16px;line-height:1.5;color:#4A6075;\">"
                + "We have received your application. Our team will review it shortly. Once approved, "
                + "you can sign in to the partner portal and upload your business licence so we can "
                + "activate full access.</p>";
        String extra = statusChip("Application received", "#00A5E8")
                + "<p style=\"margin:0 0 8px;font-size:13px;font-weight:700;letter-spacing:0.04em;"
                + "text-transform:uppercase;color:#062B4F;\">What happens next</p>"
                + "<ol style=\"margin:0 0 16px;padding-left:20px;color:#4A6075;font-size:15px;line-height:1.6;\">"
                + "<li>GoLyt reviews your application</li>"
                + "<li>You are approved to sign in</li>"
                + "<li>You upload your business licence</li>"
                + "<li>GoLyt activates full portal access</li>"
                + "</ol>"
                + "<p style=\"margin:0 0 20px;font-size:15px;line-height:1.5;color:#4A6075;\">"
                + "You cannot book travellers yet — that unlocks after licence activation.</p>";
        return partnerEmailShell(
                "Welcome to GoLyt Business Partners",
                intro,
                extra,
                "Open partner portal",
                portalUrl,
                supportHint
        );
    }

    private static String partnerActivatedHtml(JsonNode payload) {
        String name = htmlEscape(text(payload, "name", "there"));
        String legalName = htmlEscape(text(payload, "legalName", "your business"));
        String portalUrl = text(payload, "portalUrl", "");
        String referralCode = htmlEscape(text(payload, "referralCode", ""));
        String supportHint = htmlEscape(text(payload, "supportHint", ""));
        String intro = "<p style=\"margin:0 0 16px;font-size:16px;line-height:1.5;color:#4A6075;\">Hello "
                + name + ",</p>"
                + "<p style=\"margin:0 0 16px;font-size:16px;line-height:1.5;color:#4A6075;\">"
                + "Good news — <strong style=\"color:#062B4F;\">" + legalName
                + "</strong> is now activated on GoLyt.</p>"
                + "<p style=\"margin:0 0 16px;font-size:16px;line-height:1.5;color:#4A6075;\">"
                + "Your business licence was approved. You have full partner portal access: create bookings for "
                + "travellers, pay at the Business Partner rate, and manage your partner activity.</p>";
        String referralBox = StringUtils.hasText(referralCode)
                ? "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" "
                + "style=\"margin:0 0 20px;border:1px solid #D4E4EF;border-radius:8px;background:#F3F8FC;\">"
                + "<tr><td style=\"padding:14px 16px;\">"
                + "<div style=\"font-size:12px;font-weight:700;letter-spacing:0.06em;text-transform:uppercase;"
                + "color:#4A6075;margin:0 0 6px;\">Referral code</div>"
                + "<div style=\"font-size:18px;font-weight:700;color:#062B4F;font-family:Menlo,Consolas,monospace;\">"
                + referralCode + "</div>"
                + "</td></tr></table>"
                : "";
        String extra = statusChip("Activated", "#0A7A3E") + referralBox;
        return partnerEmailShell(
                "Your partner account is activated",
                intro,
                extra,
                "Sign in to partner portal",
                portalUrl,
                supportHint
        );
    }

    private static String statusChip(String label, String color) {
        return "<p style=\"margin:0 0 18px;\">"
                + "<span style=\"display:inline-block;padding:6px 10px;border-radius:999px;"
                + "background:#EEF5FA;color:" + color + ";font-size:12px;font-weight:700;"
                + "letter-spacing:0.04em;text-transform:uppercase;border:1px solid #D4E4EF;\">"
                + htmlEscape(label) + "</span></p>";
    }

    private static String partnerEmailShell(
            String title,
            String introHtml,
            String extraHtml,
            String ctaLabel,
            String portalUrlRaw,
            String supportHintEscaped
    ) {
        String titleEsc = htmlEscape(title);
        String portalUrl = StringUtils.hasText(portalUrlRaw) ? portalUrlRaw.trim() : "https://golyt.co.tz/#/partner";
        String href = htmlEscape(portalUrl);
        String cta = "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin:0 0 24px;\">"
                + "<tr><td style=\"border-radius:8px;background:#00A5E8;\">"
                + "<a href=\"" + href + "\" style=\"display:inline-block;padding:12px 18px;color:#ffffff;"
                + "text-decoration:none;font-size:15px;font-weight:700;\">"
                + htmlEscape(ctaLabel) + "</a>"
                + "</td></tr></table>";
        String support = "<p style=\"margin:0 0 8px;font-size:14px;line-height:1.5;color:#4A6075;\">"
                + "If you need help, contact GoLyt" + supportHintEscaped + ".</p>"
                + "<p style=\"margin:0;font-size:14px;color:#062B4F;font-weight:600;\">— GoLyt</p>";

        return "<!DOCTYPE html>"
                + "<html lang=\"en\">"
                + "<head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>" + titleEsc + "</title></head>"
                + "<body style=\"margin:0;padding:0;background:#EEF5FA;\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" "
                + "style=\"background:#EEF5FA;padding:24px 12px;\">"
                + "<tr><td align=\"center\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" "
                + "style=\"max-width:560px;background:#ffffff;border:1px solid #D4E4EF;border-radius:12px;"
                + "overflow:hidden;font-family:Segoe UI,Roboto,Helvetica,Arial,sans-serif;\">"
                + "<tr><td style=\"background:#062B4F;padding:20px 24px;\">"
                + "<div style=\"font-size:22px;font-weight:800;letter-spacing:0.08em;color:#ffffff;\">GOLYT</div>"
                + "<div style=\"margin-top:4px;font-size:13px;font-weight:600;color:#00A5E8;\">Business Partners</div>"
                + "</td></tr>"
                + "<tr><td style=\"height:3px;background:#00A5E8;font-size:0;line-height:0;\">&nbsp;</td></tr>"
                + "<tr><td style=\"padding:28px 24px 24px;\">"
                + "<h1 style=\"margin:0 0 16px;font-size:22px;line-height:1.3;color:#062B4F;\">" + titleEsc + "</h1>"
                + introHtml
                + extraHtml
                + cta
                + support
                + "</td></tr>"
                + "</table>"
                + "</td></tr></table>"
                + "</body></html>";
    }

    private static String htmlEscape(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(value.length() + 16);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    private JsonNode parse(String payloadJson) {
        if (!StringUtils.hasText(payloadJson)) {
            return json.nullNode();
        }
        try {
            return json.readTree(payloadJson);
        } catch (Exception ex) {
            return json.createObjectNode().put("raw", payloadJson);
        }
    }

    private static String text(JsonNode payload, String field, String fallback) {
        if (payload == null || payload.isNull() || !payload.has(field) || payload.get(field).isNull()) {
            return fallback == null ? "" : fallback;
        }
        JsonNode node = payload.get(field);
        if (node.isNumber() || node.isBoolean() || node.isTextual()) {
            String value = node.asText();
            return StringUtils.hasText(value) ? value : (fallback == null ? "" : fallback);
        }
        return fallback == null ? "" : fallback;
    }
}
