package com.sunsetbeach.util;

import java.util.Comparator;

/**
 * Names and labels in the order a person expects: case does not count and a number is read as a number, so "A2" stands
 * before "A10" and "Room 9" before "Room 10". The same order as the screens' {@code localeCompare(..., {numeric: true})}.
 * Every list the API returns has an order of its own: without one PostgreSQL returns rows as they lie on the disk, and a
 * room moved to the end of its list each time somebody was checked into it.
 */
public final class NaturalOrder implements Comparator<String> {

    public static final Comparator<String> INSTANCE = Comparator.nullsLast(new NaturalOrder());

    private NaturalOrder() {}

    @Override
    public int compare(String a, String b) {
        int i = 0;
        int j = 0;
        while (i < a.length() && j < b.length()) {
            if (isDigit(a.charAt(i)) && isDigit(b.charAt(j))) {
                int endA = endOfNumber(a, i);
                int endB = endOfNumber(b, j);
                int byNumber = compareNumbers(a.substring(i, endA), b.substring(j, endB));
                if (byNumber != 0) {
                    return byNumber;
                }
                i = endA;
                j = endB;
            } else {
                int byLetter = Character.compare(fold(a.charAt(i)), fold(b.charAt(j)));
                if (byLetter != 0) {
                    return byLetter;
                }
                i++;
                j++;
            }
        }
        int byLength = Integer.compare(a.length() - i, b.length() - j);
        // "a1" and "A01" are equal to a reader; the last word keeps the order the same on every read.
        return byLength != 0 ? byLength : a.compareTo(b);
    }

    private static char fold(char c) {
        return Character.toLowerCase(Character.toUpperCase(c));
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static int endOfNumber(String text, int from) {
        int end = from;
        while (end < text.length() && isDigit(text.charAt(end))) {
            end++;
        }
        return end;
    }

    /** Digits of any length, so a long code is not an overflow. */
    private static int compareNumbers(String a, String b) {
        String x = a.replaceFirst("^0+(?=.)", "");
        String y = b.replaceFirst("^0+(?=.)", "");
        return x.length() != y.length() ? Integer.compare(x.length(), y.length()) : x.compareTo(y);
    }
}
