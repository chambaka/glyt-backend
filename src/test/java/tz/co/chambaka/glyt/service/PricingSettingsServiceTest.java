package tz.co.chambaka.glyt.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import tz.co.chambaka.glyt.domain.PricingSettings;
import tz.co.chambaka.glyt.domain.UserAccount;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.PricingSettingsRepository;
import tz.co.chambaka.glyt.support.ServiceTestData;
import tz.co.chambaka.glyt.support.TestFixtures;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PricingConfigView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PricingConfigWrite;
import tz.co.chambaka.glyt.web.dto.GlytDtos.RetailPriceView;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PricingSettingsServiceTest {

    @Mock PricingSettingsRepository settings;
    @Mock StaffContext staff;
    @Mock Journal journal;

    private PricingSettingsService service;
    private UserAccount admin;

    @BeforeEach
    void setUp() {
        service = new PricingSettingsService(settings, staff, journal);
        admin = TestFixtures.staff(Role.ADMIN, "KIA");
        when(staff.account()).thenReturn(admin);
        when(settings.save(any(PricingSettings.class))).thenAnswer(invocation -> {
            PricingSettings row = invocation.getArgument(0);
            if (row.getId() == null) {
                row.setId(1L);
            }
            return row;
        });
    }

    private static void api(Runnable action, HttpStatus status, String message) {
        ApiException ex = ServiceTestData.expectApi(action);
        assertThat(ex.status()).isEqualTo(status);
        assertThat(ex.getMessage()).contains(message);
    }

    @Test
    void requireSeedsDefaultsWhenEmpty() {
        when(settings.findAll()).thenReturn(List.of());

        PricingSettings row = service.require();

        ArgumentCaptor<PricingSettings> saved = ArgumentCaptor.forClass(PricingSettings.class);
        verify(settings).save(saved.capture());
        assertThat(saved.getValue().getRetailAmountMinor()).isEqualTo(8900L);
        assertThat(saved.getValue().getWholesaleAmountMinor()).isEqualTo(7565L);
        assertThat(saved.getValue().getWalkInAmountMinor()).isEqualTo(8900L);
        assertThat(saved.getValue().getExcessPerKgMinor()).isEqualTo(400L);
        assertThat(saved.getValue().getCurrency()).isEqualTo("USD");
        assertThat(saved.getValue().getUnit()).isEqualTo("PER_BAG");
        assertThat(saved.getValue().getProductCode()).isEqualTo("KIA_ZNZ_HOTEL");
        assertThat(row.getId()).isEqualTo(1L);
    }

    @Test
    void requireReturnsExistingRow() {
        PricingSettings existing = TestFixtures.pricingSettings();
        when(settings.findAll()).thenReturn(List.of(existing));

        assertThat(service.require()).isSameAs(existing);
    }

    @Test
    void retailPriceMapsPublicView() {
        when(settings.findAll()).thenReturn(List.of(TestFixtures.pricingSettings()));

        RetailPriceView view = service.retailPrice();

        assertThat(view.productCode()).isEqualTo("KIA_ZNZ_HOTEL");
        assertThat(view.productName()).isEqualTo("KIA–Zanzibar hotel transfer");
        assertThat(view.description()).isEqualTo("Test retail corridor transfer.");
        assertThat(view.currency()).isEqualTo("USD");
        assertThat(view.amountMinor()).isEqualTo(8900L);
        assertThat(view.unit()).isEqualTo("PER_BAG");
    }

    @Test
    void getConfigRequiresStaffAndMapsAdminView() {
        when(settings.findAll()).thenReturn(List.of(TestFixtures.pricingSettings()));

        PricingConfigView view = service.getConfig();

        verify(staff).requireStaff();
        assertThat(view.retailAmountMinor()).isEqualTo(8900L);
        assertThat(view.wholesaleAmountMinor()).isEqualTo(7565L);
        assertThat(view.walkInAmountMinor()).isEqualTo(8900L);
        assertThat(view.excessPerKgMinor()).isEqualTo(400L);
        assertThat(view.updatedAt()).isEqualTo("2026-01-01T00:00:00Z");
    }

    @Test
    void updateConfigValidatesAmountsAndNormalisesFields() {
        PricingSettings existing = TestFixtures.pricingSettings();
        when(settings.findAll()).thenReturn(List.of(existing));

        api(() -> service.updateConfig(new PricingConfigWrite(0L, null, null, null, null, null, null, null, null)),
                HttpStatus.BAD_REQUEST, "Retail amount must be positive");
        api(() -> service.updateConfig(new PricingConfigWrite(null, -1L, null, null, null, null, null, null, null)),
                HttpStatus.BAD_REQUEST, "Wholesale amount must be positive");

        PricingConfigView view = service.updateConfig(new PricingConfigWrite(
                9900L, 6500L, 8800L, 500L, " usd ", " per_bag ", " CODE ", " Name ", " Desc "));

        verify(staff, org.mockito.Mockito.atLeastOnce()).require(Role.ADMIN);
        assertThat(existing.getRetailAmountMinor()).isEqualTo(9900L);
        assertThat(existing.getWholesaleAmountMinor()).isEqualTo(6500L);
        assertThat(existing.getWalkInAmountMinor()).isEqualTo(8800L);
        assertThat(existing.getExcessPerKgMinor()).isEqualTo(500L);
        assertThat(existing.getCurrency()).isEqualTo("USD");
        assertThat(existing.getUnit()).isEqualTo("PER_BAG");
        assertThat(existing.getProductCode()).isEqualTo("CODE");
        assertThat(existing.getProductName()).isEqualTo("Name");
        assertThat(existing.getProductDescription()).isEqualTo("Desc");
        assertThat(view.retailAmountMinor()).isEqualTo(9900L);
        assertThat(view.wholesaleAmountMinor()).isEqualTo(6500L);
        verify(journal).audit(null, admin, "OPS",
                "pricing updated retail=9900 wholesale=6500 walkIn=8800 excessPerKg=500 USD", null, null);
    }
}
