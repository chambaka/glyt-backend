package tz.co.chambaka.glyt.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class QuoteMathTest {

    @Test
    void excessKgAcrossBags() {
        assertThat(QuoteMath.excessKgTotal(2, 25.0)).isEqualTo(10L);
        assertThat(QuoteMath.excessKgTotal(2, 20.0)).isZero();
        assertThat(QuoteMath.excessKgTotal(1, null)).isZero();
    }

    @Test
    void amountsMatchBrdRetailAndPartner() {
        long retailBase = QuoteMath.baseAmountMinor(8900L, 1);
        long partnerBase = QuoteMath.baseAmountMinor(7565L, 1);
        long excess = QuoteMath.excessAmountMinor(5L, 400L);
        assertThat(retailBase).isEqualTo(8900L);
        assertThat(partnerBase).isEqualTo(7565L);
        assertThat(excess).isEqualTo(2000L);
        assertThat(QuoteMath.totalAmountMinor(partnerBase, excess)).isEqualTo(9565L);
    }
}
