package tz.co.chambaka.glyt.bootstrap;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import tz.co.chambaka.glyt.domain.ServiceCatalogItem;
import tz.co.chambaka.glyt.domain.ServicePrice;
import tz.co.chambaka.glyt.repo.ServiceCatalogRepository;
import tz.co.chambaka.glyt.repo.ServicePriceRepository;

/**
 * Seeds the retail corridor service when the catalog is empty.
 * amountMinor uses currency minor units (USD cents): 8900 = USD 89.00.
 * Website quote totals divide by 100 for display, matching this convention.
 */
@Component
@Order(25)
public class ServiceCatalogSeeder implements CommandLineRunner {

    private final ServiceCatalogRepository services;
    private final ServicePriceRepository prices;

    public ServiceCatalogSeeder(ServiceCatalogRepository services, ServicePriceRepository prices) {
        this.services = services;
        this.prices = prices;
    }

    @Override
    public void run(String... args) {
        if (services.count() > 0) {
            return;
        }
        ServiceCatalogItem item = new ServiceCatalogItem();
        item.setCode("RETAIL");
        item.setName("KIA–Zanzibar hotel transfer");
        item.setDescription("Retail corridor transfer: bags collected at KIA, airline cargo, hotel delivery in Zanzibar. USD 89.00 per bag.");
        item.setActive(true);
        item.setSortOrder(10);
        services.save(item);

        ServicePrice price = new ServicePrice();
        price.setService(item);
        price.setCurrency("USD");
        price.setAmountMinor(8900L);
        price.setUnit("PER_BAG");
        price.setActive(true);
        prices.save(price);
    }
}
