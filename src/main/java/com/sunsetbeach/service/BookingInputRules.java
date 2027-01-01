package com.sunsetbeach.service;

import com.sunsetbeach.util.MoneyText;
import com.sunsetbeach.error.ValidationException;
import com.sunsetbeach.model.FolioPaymentInput;
import org.openapitools.jackson.nullable.JsonNullable;
import java.math.BigDecimal;
import java.time.temporal.ChronoUnit;
import java.time.LocalDate;

/**
 * Reading and bounding what a booking request carries (stay length, quote dates, party figures, a
 * room-unit id, a folio amount). Pure - the {@link BookingService} entry points own the transactions.
 */
final class BookingInputRules {

    private BookingInputRules() {
    }

    static void requireReasonableLength(LocalDate checkIn, LocalDate checkOut) {
        if (ChronoUnit.DAYS.between(checkIn, checkOut) > BookingService.MAX_NEW_STAY_NIGHTS) {
            throw ValidationException.field("checkOut", "A stay can be at most " + BookingService.MAX_NEW_STAY_NIGHTS + " nights - book a longer one in parts");
        }
    }

    static LocalDate parseQuoteDate(String field, String value) {
        try {
            return LocalDate.parse(value);
        } catch (java.time.format.DateTimeParseException e) {
            throw ValidationException.field(field, "must be a valid date (YYYY-MM-DD)");
        }
    }

    /** The sentence for a party above the room's capacity (accepted, never blocked - an extra bed is real); null when it fits. */
    static String overCapacityWarning(int partySize, Integer capacity) {
        if (capacity == null || partySize <= capacity) {
            return null;
        }
        return partySize + " guests in a room that sleeps " + capacity + " - check an extra bed is arranged";
    }

    /**
     * {@code children} is optional with a default of 0 in openapi.yaml, but an explicit JSON
     * {@code null} still arrives as null - it means the same thing as leaving it out.
     */
    static int childrenOrZero(Integer children) {
        return children != null ? children : 0;
    }

    static String requireRoomUnitIdPresent(JsonNullable<String> roomUnitId) {
        if (!roomUnitId.isPresent()) {
            throw ValidationException.field("roomUnitId", "The room must be given (send null to remove it)");
        }
        return roomUnitId.get();
    }

    static BigDecimal parseFolioAmount(FolioPaymentInput input) {
        return parseFolioAmount(input.getAmount());
    }

    static BigDecimal parseFolioAmount(String text) {
        BigDecimal amount = MoneyText.parse("amount", text);
        if (amount.signum() <= 0) {
            throw ValidationException.field("amount", "amount must be greater than zero");
        }
        return amount;
    }
}
