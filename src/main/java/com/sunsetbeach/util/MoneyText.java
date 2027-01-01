package com.sunsetbeach.util;

import com.sunsetbeach.error.ValidationException;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * An amount of baht a client sent, checked the same way everywhere: a number, with at most two decimals (satang). Three
 * decimals used to reach {@code setScale(2, UNNECESSARY)} or {@code numeric(12,2)} - an {@code ArithmeticException}
 * (a 500) or a silent rounding. Now it is a 400 with {@link #TOO_MANY_DECIMALS} on the amount's own field.
 */
public final class MoneyText {

    public static final String TOO_MANY_DECIMALS = "At most 2 decimals";

    /** The most a room night can cost: 90 nights of it still fit the booking's total (numeric(10,2)). */
    private static final BigDecimal MAX_ROOM_PRICE = new BigDecimal("999999.99");

    private MoneyText() {}

    /** A room's price per night: exact to the satang, and small enough to be stored (a longer one used to be a 500). */
    public static BigDecimal roomPrice(String field, BigDecimal amount) {
        if (amount != null && amount.compareTo(MAX_ROOM_PRICE) > 0) {
            throw ValidationException.field(field, "A price per night must be less than ฿1,000,000");
        }
        return exactToSatang(field, amount);
    }

    /** The largest amount a price, payment or total column holds ({@code numeric(10,2)}). */
    public static final BigDecimal MAX = new BigDecimal("99999999.99");

    public static final String TOO_LARGE = "At most \u0e3f99,999,999.99";

    /** Beyond {@link #MAX} either way. Counts digits first, so a "1e1000000" is never written out. */
    public static boolean isTooLarge(BigDecimal amount) {
        return amount.signum() != 0 && ((long) amount.precision() - amount.scale() > 8 || amount.abs().compareTo(MAX) > 0);
    }

    /** The amount as typed, scaled to two decimals. {@code field} is where a refusal is reported. */
    public static BigDecimal parse(String field, String text) {
        if (text == null || text.isBlank()) {
            throw ValidationException.field(field, "must be a decimal number");
        }
        BigDecimal amount;
        try {
            amount = new BigDecimal(text.trim());
        } catch (NumberFormatException e) {
            throw ValidationException.field(field, "must be a decimal number");
        }
        return exactToSatang(field, amount);
    }

    /** An amount already parsed from JSON, refused when it has satang fractions or does not fit the column (it used to be a 500). */
    public static BigDecimal exactToSatang(String field, BigDecimal amount) {
        if (amount == null) {
            return null;
        }
        if (isTooLarge(amount)) {
            throw ValidationException.field(field, TOO_LARGE);
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            throw ValidationException.field(field, TOO_MANY_DECIMALS);
        }
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }
}
