package tz.co.chambaka.glyt.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Singleton corridor pricing edited from Ops → Configuration.
 * Amounts are currency minor units (USD cents): 8900 = USD 89.00.
 */
@Entity
@Table(name = "pricing_settings")
@Getter
@Setter
@NoArgsConstructor
public class PricingSettings {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "retail_amount_minor", nullable = false)
    private long retailAmountMinor = 8900L;

    /** Business Partner standard rate (15% of retail): USD 75.65. */
    @Column(name = "wholesale_amount_minor", nullable = false)
    private long wholesaleAmountMinor = 7565L;

    /** Walk-in desk rate; defaults to retail. */
    @Column(name = "walk_in_amount_minor", nullable = false)
    private long walkInAmountMinor = 8900L;

    /** Retail excess surcharge per kg above the 20 kg allowance. */
    @Column(name = "excess_per_kg_minor", nullable = false)
    private long excessPerKgMinor = 400L;

    @Column(nullable = false, length = 3)
    private String currency = "USD";

    @Column(nullable = false, length = 40)
    private String unit = "PER_BAG";

    @Column(name = "product_code", nullable = false, length = 40)
    private String productCode = "KIA_ZNZ_HOTEL";

    @Column(name = "product_name", nullable = false, length = 120)
    private String productName = "KIA–Zanzibar hotel transfer";

    @Column(name = "product_description", length = 2000)
    private String productDescription =
            "Retail corridor transfer — bags collected at KIA, airline cargo, hotel delivery in Zanzibar.";

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }
}
