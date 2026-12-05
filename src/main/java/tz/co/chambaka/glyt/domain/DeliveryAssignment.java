package tz.co.chambaka.glyt.domain;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity
@Table(name = "delivery_assignments", indexes = {
        @Index(columnList = "bag_id,status"), @Index(columnList = "driver_id,updatedAt")})
@Getter
@Setter
public class DeliveryAssignment {
    public enum Status { ASSIGNED, IN_TRANSIT, DELIVERED, FAILED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bag_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Bag bag;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "driver_id")
    private UserAccount driver;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private Status status = Status.ASSIGNED;
    @Column(columnDefinition = "text")
    private String notes;
    @Column(columnDefinition = "text")
    private String failedReason;
    private Instant createdAt = Instant.now();
    private Instant updatedAt = createdAt;
}
