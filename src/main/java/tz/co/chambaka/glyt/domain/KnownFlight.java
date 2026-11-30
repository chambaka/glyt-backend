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
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tz.co.chambaka.glyt.domain.enums.FlightCorridor;

import java.time.Instant;

@Entity
@Table(
        name = "known_flights",
        uniqueConstraints = @UniqueConstraint(name = "uk_known_flights_corridor_code", columnNames = {"corridor", "code"})
)
@Getter
@Setter
@NoArgsConstructor
public class KnownFlight {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Normalized flight number, e.g. KQ 480. */
    @Column(nullable = false, length = 16)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private FlightCorridor corridor;

    /** Optional route hint shown in dropdowns, e.g. Nairobi → JRO. */
    @Column(length = 80)
    private String routeNote;

    /** Optional IATA airline code when known. */
    @Column(length = 8)
    private String airlineCode;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder = 100;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }
}
