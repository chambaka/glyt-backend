package tz.co.chambaka.glyt.domain.enums;

public enum BagStatus {
    BOOKED,
    RECEIVED_KIA,
    SEALED,
    HANDED_AIRLINE,
    RECEIVED_ZNZ,
    STORED,
    READY,
    IN_TRANSIT_HOTEL,
    DELIVERED_HOTEL,
    COLLECTED,
    CANCELLED;

    public int rank() {
        return switch (this) {
            case BOOKED -> 0;
            case RECEIVED_KIA -> 1;
            case SEALED -> 2;
            case HANDED_AIRLINE -> 3;
            case RECEIVED_ZNZ -> 4;
            case STORED -> 5;
            case READY -> 6;
            case IN_TRANSIT_HOTEL -> 7;
            case DELIVERED_HOTEL -> 8;
            case COLLECTED -> 9;
            case CANCELLED -> -1;
        };
    }

    public String staffLabel() {
        return switch (this) {
            case BOOKED -> "Booked";
            case RECEIVED_KIA -> "Received at KIA";
            case SEALED -> "Sealed / ready for transfer";
            case HANDED_AIRLINE -> "Handed to airline";
            case RECEIVED_ZNZ -> "Received in Zanzibar";
            case STORED -> "Stored in Zanzibar";
            case READY -> "Ready for collection";
            case IN_TRANSIT_HOTEL -> "En route to hotel";
            case DELIVERED_HOTEL -> "Delivered to hotel";
            case COLLECTED -> "Collected";
            case CANCELLED -> "Cancelled";
        };
    }

    public String customerLabel() {
        return switch (this) {
            case BOOKED -> "Booking confirmed";
            case RECEIVED_KIA, SEALED -> "Collected at Kilimanjaro";
            case HANDED_AIRLINE -> "Departed to Zanzibar";
            case RECEIVED_ZNZ -> "Arrived in Zanzibar";
            case STORED, READY -> "In Zanzibar";
            case IN_TRANSIT_HOTEL -> "On the way to your hotel";
            case DELIVERED_HOTEL -> "Delivered to hotel";
            case COLLECTED -> "Collected";
            case CANCELLED -> "Booking cancelled";
        };
    }

    public boolean isTerminal() {
        return this == DELIVERED_HOTEL || this == COLLECTED || this == CANCELLED;
    }
}
