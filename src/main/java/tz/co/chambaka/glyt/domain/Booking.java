package tz.co.chambaka.glyt.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "bookings")
@Getter
@Setter
@NoArgsConstructor
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String bookingNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id")
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "quotation_id")
    private Quotation quotation;

    /** Amendment top-up quote created at intake for overweight / extra bags. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "intake_top_up_quotation_id")
    private Quotation intakeTopUpQuotation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "partner_id")
    private Partner partner;

    @Column(nullable = false)
    private String status = "OPEN";

    @Column(nullable = false)
    private String internationalArrivalFlight;

    @Column(nullable = false)
    private String kiaArrivalDate;

    @Column(nullable = false)
    private String zanzibarTravelDate;

    @Column(nullable = false)
    private String zanzibarDepartureDate;

    private String zanzibarFlight;
    private String tourOperator;
    private String bookingReference;
    private String zanzibarHotel;

    @Column(length = 2000)
    private String notes;

    /** INDIVIDUAL | PARTNER | WALK_IN */
    @Column(nullable = false, length = 40)
    private String channel = "INDIVIDUAL";

    @Column(length = 120)
    private String acquisitionSource;

    @Column(length = 80)
    private String referralCode;

    private Integer estimatedBagCount;

    private Double estimatedWeightKgPerBag;

    @Column(length = 80)
    private String countryOfResidence;

    /** INCLUDED | OPTIONAL_UPGRADE — commercial packaging for partner-channel bookings. */
    @Column(name = "package_mode", length = 40)
    private String packageMode;

    /** Guest-facing amount in minor units (may differ from wholesale billed amount). */
    @Column(name = "guest_facing_amount_minor")
    private Long guestFacingAmountMinor;

    @Column(name = "guest_facing_currency", length = 3)
    private String guestFacingCurrency;

    private Instant termsAcceptedAt;

    @Column(nullable = false)
    private boolean personalEffectsDeclared = false;

    @Column(nullable = false)
    private boolean amendmentApproved = false;

    @Column(length = 500)
    private String intakeHoldReason;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }
}
