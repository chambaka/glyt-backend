package tz.co.chambaka.glyt.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tz.co.chambaka.glyt.service.CustomerPortalService;
import tz.co.chambaka.glyt.service.PricingSettingsService;
import tz.co.chambaka.glyt.web.dto.GlytDtos.QuoteRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.QuotationView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.RetailPriceView;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlatformControllerTest {

    @Mock
    CustomerPortalService portal;
    @Mock
    PricingSettingsService pricing;
    @Mock
    QuotationView quotation;
    @Mock
    RetailPriceView retailPrice;
    @InjectMocks
    PlatformController controller;

    @Test
    void pricingDelegates() {
        when(pricing.retailPrice()).thenReturn(retailPrice);
        assertThat(controller.pricing()).isSameAs(retailPrice);
    }

    @Test
    void quoteUsesPublicFlag() {
        QuoteRequest request = mock(QuoteRequest.class);
        when(portal.createQuote(request, false)).thenReturn(quotation);
        assertThat(controller.quote(request)).isSameAs(quotation);
    }

    @Test
    void getQuoteDelegates() {
        when(portal.getQuote(4L)).thenReturn(quotation);
        assertThat(controller.getQuote(4L)).isSameAs(quotation);
    }
}
