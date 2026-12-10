package tz.co.chambaka.glyt.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tz.co.chambaka.glyt.domain.enums.PartnerLicenceStatus;
import tz.co.chambaka.glyt.domain.enums.PartnerStatus;

import java.time.Instant;

@Entity
@Table(name = "partners")
@Getter
@Setter
@NoArgsConstructor
public class Partner {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "legal_name", nullable = false)
    private String legalName;

    @Column(name = "display_name", length = 160)
    private String displayName;

    /** Optional CSS color for portal header, e.g. #F5C518. */
    @Column(name = "brand_primary", length = 20)
    private String brandPrimary;

    @Column(nullable = false, length = 80)
    private String country;

    @Column(name = "contact_person", nullable = false)
    private String contactPerson;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String phone;

    @Column(name = "registration_details", length = 2000)
    private String registrationDetails;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PartnerStatus status = PartnerStatus.PENDING;

    @Column(name = "referral_code", nullable = false, unique = true, length = 40)
    private String referralCode;

    @Column(name = "wholesale_rate_minor")
    private Long wholesaleRateMinor;

    @Column(nullable = false, length = 3)
    private String currency = "USD";

    @Enumerated(EnumType.STRING)
    @Column(name = "licence_status", nullable = false, length = 20)
    private PartnerLicenceStatus licenceStatus = PartnerLicenceStatus.NONE;

    @Column(name = "licence_object_key", length = 512)
    private String licenceObjectKey;

    @Column(name = "licence_file_name", length = 255)
    private String licenceFileName;

    @Column(name = "licence_content_type", length = 120)
    private String licenceContentType;

    @Column(name = "licence_uploaded_at")
    private Instant licenceUploadedAt;

    @Column(name = "licence_rejection_reason", length = 1000)
    private String licenceRejectionReason;

    @Column(name = "licence_reviewed_at")
    private Instant licenceReviewedAt;

    @Column(name = "licence_reviewed_by", length = 160)
    private String licenceReviewedBy;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "token_version", nullable = false)
    private int tokenVersion = 0;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }
}
