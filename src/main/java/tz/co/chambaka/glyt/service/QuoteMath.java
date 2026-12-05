package tz.co.chambaka.glyt.service;

/**
 * Shared bag-quote arithmetic for retail, walk-in, and Business Partner channels.
 * Excess is charged per kg above the 20 kg allowance on each bag.
 */
public final class QuoteMath {

    public static final double ALLOWANCE_KG = 20.0;

    private QuoteMath() {
    }

    /** Total excess kilograms across {@code bagCount} bags at the given estimated kg/bag. */
    public static long excessKgTotal(int bagCount, Double estimatedWeightKgPerBag) {
        if (bagCount < 1 || estimatedWeightKgPerBag == null || estimatedWeightKgPerBag <= 0) {
            return 0L;
        }
        double excessPerBag = Math.max(0.0, estimatedWeightKgPerBag - ALLOWANCE_KG);
        return Math.round(excessPerBag * bagCount);
    }

    /** Excess kilograms for a single bag at actual intake weight. */
    public static long excessKgForWeight(double weightKg) {
        if (weightKg <= 0) {
            return 0L;
        }
        return Math.round(Math.max(0.0, weightKg - ALLOWANCE_KG));
    }

    public static long excessAmountMinor(long excessKg, long excessPerKgMinor) {
        if (excessKg <= 0 || excessPerKgMinor <= 0) {
            return 0L;
        }
        return excessKg * excessPerKgMinor;
    }

    public static long baseAmountMinor(long unitRateMinor, int bagCount) {
        return unitRateMinor * Math.max(0, bagCount);
    }

    public static long totalAmountMinor(long baseAmountMinor, long excessAmountMinor) {
        return baseAmountMinor + excessAmountMinor;
    }
}
