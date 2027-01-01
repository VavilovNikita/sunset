package com.sunsetbeach.util;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;

/**
 * How a typed search is compared with a guest's name and phone number, for the bookings and the guests lists alike.
 * The stored side is folded by the database functions of V184 ({@code sunset_search_text}, {@code sunset_digits}),
 * the typed side here by the same rules - change the two together.
 */
public final class SearchText {

    /** The escape character of every LIKE built on {@link #literal}. */
    public static final char ESCAPE = '\\';

    private SearchText() {
    }

    /** Lower case without accents: "Müller" is "muller". */
    public static String fold(String value) {
        return Normalizer.normalize(value.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("[\\u0300-\\u036f]", "")
                .replace("ß", "ss")
                .replace("ø", "o")
                .replace("ł", "l")
                .replace("đ", "d");
    }

    /**
     * The digits to look for in a stored number, or null when {@code typed} is not a phone number (a letter in it, or
     * fewer than four digits). The country code and the leading 0 are left off, so "0811112222" finds "+66811112222" and
     * the other way round; a short piece keeps what was typed.
     */
    public static String phoneDigits(String typed) {
        if (!typed.trim().matches("[+()\\-./\\s\\u00a00-9]+")) {
            return null;
        }
        String digits = typed.replaceAll("[^0-9]", "");
        if (digits.length() < 4) {
            return null;
        }
        String national = digits.replaceFirst("^00", "").replaceFirst("^66", "").replaceFirst("^0", "");
        return national.length() >= 4 ? national : digits;
    }

    /** Every word of {@code typed} somewhere in the name, in any order. */
    public static Predicate nameMatches(CriteriaBuilder cb, Expression<String> name, String typed) {
        Expression<String> folded = cb.function("sunset_search_text", String.class, name);
        return cb.and(Arrays.stream(fold(typed).trim().split("\\s+"))
                .map(word -> cb.like(folded, contains(word), ESCAPE))
                .toArray(Predicate[]::new));
    }

    /** The phone number contains the digits typed or, as it is written, the text typed ("ext. 5"). */
    public static Predicate phoneMatches(CriteriaBuilder cb, Expression<String> phone, String typed) {
        String digits = phoneDigits(typed);
        Predicate asWritten = cb.like(cb.lower(phone), contains(typed.trim().toLowerCase(Locale.ROOT)), ESCAPE);
        return digits == null
                ? asWritten
                : cb.or(asWritten, cb.like(cb.function("sunset_digits", String.class, phone), contains(digits)));
    }

    private static String contains(String part) {
        return "%" + literal(part) + "%";
    }

    /** What was typed, with LIKE's own wildcards meaning themselves. */
    public static String literal(String part) {
        return part.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
