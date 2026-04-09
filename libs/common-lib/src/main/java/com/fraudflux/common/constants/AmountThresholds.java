package com.fraudflux.common.constants;

import java.math.BigDecimal;

/**
 * Amount thresholds shared by the fraud and risk services.
 *
 * The fraud service uses {@link #HIGH_AMOUNT_THRESHOLD} to decide whether to raise the
 * HIGH_AMOUNT flag; the risk service uses the same value as the floor of its scoring ramp.
 * They live here so the two cannot drift apart — a ramp that started anywhere other than
 * the flag threshold would either score unflagged amounts or flag amounts scoring zero.
 */
public final class AmountThresholds {

    private AmountThresholds() {}

    /** Amounts strictly above this raise HIGH_AMOUNT and enter the scoring ramp. */
    public static final BigDecimal HIGH_AMOUNT_THRESHOLD = new BigDecimal("10000");

    /** Amounts at or above this saturate the amount signal at its maximum contribution. */
    public static final BigDecimal HIGH_AMOUNT_CEILING = new BigDecimal("100000");
}
