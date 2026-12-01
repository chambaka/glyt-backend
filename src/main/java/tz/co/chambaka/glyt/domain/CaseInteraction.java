package tz.co.chambaka.glyt.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import tz.co.chambaka.glyt.domain.enums.OpsEnums.InteractionChannel;

import java.time.Instant;

@Entity
@Table(name = "case_interactions")
@Getter
@Setter
@NoArgsConstructor
public class CaseInteraction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "case_id")
    private SupportCase supportCase;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "officer_id")
    private UserAccount officer;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InteractionChannel channel;

    @Column(nullable = false, length = 4000)
    private String summary;

    @Column(name = "follow_up_at")
    private Instant followUpAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
}
