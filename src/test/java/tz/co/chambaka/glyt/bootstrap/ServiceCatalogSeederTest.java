package tz.co.chambaka.glyt.bootstrap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tz.co.chambaka.glyt.domain.ServiceCatalogItem;
import tz.co.chambaka.glyt.domain.ServicePrice;
import tz.co.chambaka.glyt.repo.ServiceCatalogRepository;
import tz.co.chambaka.glyt.repo.ServicePriceRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ServiceCatalogSeederTest {

    @Mock ServiceCatalogRepository services;
    @Mock ServicePriceRepository prices;

    @Test
    void skipsWhenCatalogNotEmpty() throws Exception {
        when(services.count()).thenReturn(2L);
        new ServiceCatalogSeeder(services, prices).run();
        verify(services, never()).save(any());
        verify(prices, never()).save(any());
    }

    @Test
    void seedsRetailUsdEightyNineWhenEmpty() throws Exception {
        when(services.count()).thenReturn(0L);
        when(services.save(any(ServiceCatalogItem.class))).thenAnswer(invocation -> invocation.getArgument(0));

        new ServiceCatalogSeeder(services, prices).run();

        ArgumentCaptor<ServiceCatalogItem> item = ArgumentCaptor.forClass(ServiceCatalogItem.class);
        ArgumentCaptor<ServicePrice> price = ArgumentCaptor.forClass(ServicePrice.class);
        verify(services).save(item.capture());
        verify(prices).save(price.capture());
        assertThat(item.getValue().getCode()).isEqualTo("RETAIL");
        assertThat(item.getValue().getName()).contains("KIA–Zanzibar");
        assertThat(price.getValue().getCurrency()).isEqualTo("USD");
        assertThat(price.getValue().getAmountMinor()).isEqualTo(8900L);
        assertThat(price.getValue().getUnit()).isEqualTo("PER_BAG");
    }
}
