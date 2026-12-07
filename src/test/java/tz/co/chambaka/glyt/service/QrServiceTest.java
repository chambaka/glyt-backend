package tz.co.chambaka.glyt.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import tz.co.chambaka.glyt.config.AppProperties;
import tz.co.chambaka.glyt.domain.Bag;
import tz.co.chambaka.glyt.domain.BagLabel;
import tz.co.chambaka.glyt.domain.enums.BagLabelStatus;
import tz.co.chambaka.glyt.domain.enums.BagStatus;
import tz.co.chambaka.glyt.repo.BagLabelRepository;
import tz.co.chambaka.glyt.repo.BagRepository;
import tz.co.chambaka.glyt.support.ServiceTestData;
import tz.co.chambaka.glyt.support.TestFixtures;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.BagDetail;
import tz.co.chambaka.glyt.web.dto.GlytDtos.QrResolveResult;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class QrServiceTest {

    @Mock BagRepository bags;
    @Mock BagQueryService queries;
    @Mock BagLabelRepository labels;
    @Mock AppProperties properties;
    @InjectMocks QrService service;

    @BeforeEach
    void stubOpsBase() {
        when(properties.ops()).thenReturn(TestFixtures.appProperties().ops());
    }

    @Test
    void pngReturnsAValidPngImage() {
        Bag bag = ServiceTestData.bag(1L, BagStatus.BOOKED);
        when(bags.findById(1L)).thenReturn(Optional.of(bag));

        byte[] png = service.png(1L);

        assertThat(png).hasSizeGreaterThan(100);
        assertThat(png[0]).isEqualTo((byte) 0x89);
        assertThat(new String(png, 1, 3)).isEqualTo("PNG");
        assertThat(BagQrLinks.lostAndFoundUrl(TestFixtures.appProperties(), bag.getCode()))
                .contains("/#/lost-and-found?bag=");
    }

    @Test
    void pngFailsForUnknownBag() {
        when(bags.findById(2L)).thenReturn(Optional.empty());
        ApiException ex = ServiceTestData.expectApi(() -> service.png(2L));
        assertThat(ex.status()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void pngReportsEncodingFailureAsServerError() {
        Bag bag = ServiceTestData.bag(1L, BagStatus.BOOKED);
        bag.setCode("X".repeat(5000)); // larger than the biggest QR symbol
        when(bags.findById(1L)).thenReturn(Optional.of(bag));
        ApiException ex = ServiceTestData.expectApi(() -> service.png(1L));
        assertThat(ex.status()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(ex.getMessage()).contains("QR code could not be created");
    }

    @Test
    void scanRejectsBlankInput() {
        for (String raw : new String[]{null, "", "   "}) {
            ApiException ex = ServiceTestData.expectApi(() -> service.scan(raw));
            assertThat(ex.status()).isEqualTo(HttpStatus.BAD_REQUEST);
        }
    }

    @Test
    void scanNormalisesAllSupportedFormats() {
        BagDetail detail = mock(BagDetail.class);
        when(queries.byCode("GL-1")).thenReturn(detail);

        assertThat(service.scan("GL-1")).isSameAs(detail);
        assertThat(service.scan("  GL-1  ")).isSameAs(detail);
        assertThat(service.scan("golyt:GL-1")).isSameAs(detail);
        assertThat(service.scan("GOLYT:GL-1")).isSameAs(detail);
        assertThat(service.scan("https://golyt.co.tz/track/GL-1")).isSameAs(detail);
        assertThat(service.scan("https://golyt.co.tz/#/lost-and-found?bag=GL-1")).isSameAs(detail);
        assertThat(service.scan("https://golyt.co.tz/#/lost-and-found?bag=GL-1&x=1")).isSameAs(detail);
        assertThat(service.scan("https://golyt.co.tz/page?code=GL-1")).isSameAs(detail);
        verify(queries, org.mockito.Mockito.times(8)).byCode("GL-1");
    }

    @Test
    void extractNamedCodeFromHashQuery() {
        assertThat(QrService.extractNamedCode("https://x/#/lost-and-found?bag=BG-42")).isEqualTo("BG-42");
        assertThat(QrService.extractNamedCode("golyt:BG-1")).isNull();
    }

    @Test
    void scanKeepsHttpPrefixedCodeWithoutSlash() {
        BagDetail detail = mock(BagDetail.class);
        when(queries.byCode("httpcode")).thenReturn(detail);
        assertThat(service.scan("httpcode")).isSameAs(detail);
    }

    @Test
    void resolveReturnsBagWhenRegistered() {
        BagDetail detail = mock(BagDetail.class);
        when(queries.byCode("BG-1")).thenReturn(detail);
        QrResolveResult result = service.resolve("golyt:BG-1");
        assertThat(result.type()).isEqualTo("BAG");
        assertThat(result.code()).isEqualTo("BG-1");
        assertThat(result.bag()).isSameAs(detail);
    }

    @Test
    void resolveReturnsUnusedLabel() {
        when(queries.byCode("BG-2")).thenThrow(new ApiException(HttpStatus.NOT_FOUND, "Bag was not found."));
        BagLabel label = new BagLabel();
        label.setCode("BG-2");
        label.setStatus(BagLabelStatus.UNUSED);
        when(labels.findByCodeIgnoreCase("BG-2")).thenReturn(Optional.of(label));

        QrResolveResult result = service.resolve("BG-2");
        assertThat(result.type()).isEqualTo("UNUSED_LABEL");
        assertThat(result.code()).isEqualTo("BG-2");
        assertThat(result.bag()).isNull();
    }

    @Test
    void resolveReturnsUnknown() {
        when(queries.byCode("NOPE")).thenThrow(new ApiException(HttpStatus.NOT_FOUND, "Bag was not found."));
        when(labels.findByCodeIgnoreCase("NOPE")).thenReturn(Optional.empty());
        QrResolveResult result = service.resolve("NOPE");
        assertThat(result.type()).isEqualTo("UNKNOWN");
        assertThat(result.code()).isEqualTo("NOPE");
    }
}
