package tz.co.chambaka.glyt.domain.enums;

public enum PartnerStatus {
    PENDING,
    APPROVED,
    ACTIVATED,
    DISABLED;

    /** Account may sign in (identity approved or fully activated). */
    public boolean canLogin() {
        return this == APPROVED || this == ACTIVATED;
    }

    /** Full partner portal (bookings, payments, customers, referrals). */
    public boolean isActivated() {
        return this == ACTIVATED;
    }
}
