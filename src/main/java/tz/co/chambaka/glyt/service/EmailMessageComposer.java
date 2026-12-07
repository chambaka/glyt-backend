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
