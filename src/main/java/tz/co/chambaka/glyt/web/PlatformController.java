package tz.co.chambaka.glyt.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tz.co.chambaka.glyt.service.CustomerPortalService;
import tz.co.chambaka.glyt.service.PricingSettingsService;
import tz.co.chambaka.glyt.web.dto.GlytDtos.QuoteRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.QuotationView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.RetailPriceView;

@RestController
@RequestMapping("/api/v1")
public class PlatformController {

    private final CustomerPortalService portal;
    private final PricingSettingsService pricing;

    public PlatformController(CustomerPortalService portal, PricingSettingsService pricing) {
        this.portal = portal;
        this.pricing = pricing;
    }

    @GetMapping("/pricing")
    public RetailPriceView pricing() {
        return pricing.retailPrice();
    }

    @PostMapping("/quotations")
    public QuotationView quote(@RequestBody QuoteRequest request) {
        return portal.createQuote(request, false);
    }

    @GetMapping("/quotations/{id}")
    public QuotationView getQuote(@PathVariable Long id) {
        return portal.getQuote(id);
    }
}
