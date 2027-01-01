package com.sunsetbeach.service;

import com.sunsetbeach.entity.BookingEntity;
import com.sunsetbeach.model.BookingSortField;
import com.sunsetbeach.model.OccupancyStatus;
import com.sunsetbeach.util.SearchText;
import java.time.LocalDate;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;

/**
 * The query building of the Bookings list: the default order (guests in the room now, then arrivals,
 * then the past), the sortable columns and the free-text search. Pure - {@link BookingService#list}
 * owns the (read-only) transaction that runs the specification.
 */
final class BookingListSpecs {

    private BookingListSpecs() {
    }

    /**
     * The list's order when none is asked for: who is in the room now first (checked in and not yet gone - an
     * overstaying guest included - soonest departure on top), then arrivals still to come by date ascending (today
     * first), then the past, latest first. Without the first group a guest who has lived here since last week sorted
     * after a booking for 2036. Built as the specification's own ORDER BY, so the pageable stays unsorted.
     */
    static Specification<BookingEntity> nearestArrivalsFirst(LocalDate today) {
        return (root, query, cb) -> {
            if (query.getResultType() != Long.class && query.getResultType() != long.class) {
                var inHouse = cb.equal(root.get("occupancyStatus"), OccupancyStatus.CHECKED_IN);
                var upcoming = cb.greaterThanOrEqualTo(root.<LocalDate>get("checkIn"), today);
                query.orderBy(
                        cb.asc(cb.selectCase().when(inHouse, 0).when(upcoming, 1).otherwise(2)),
                        cb.asc(cb.selectCase()
                                .when(inHouse, root.<LocalDate>get("checkOut"))
                                .when(upcoming, root.<LocalDate>get("checkIn"))
                                .otherwise(cb.nullLiteral(LocalDate.class))),
                        cb.desc(root.get("checkIn")),
                        cb.asc(root.get("id")));
            }
            return null;
        };
    }

    static String sortProperty(BookingSortField field) {
        return switch (field) {
            case GUEST_NAME -> "guestName";
            case ROOM -> "room.name";
            case CHECK_IN -> "checkIn";
            case CHECK_OUT -> "checkOut";
            case TOTAL_PRICE -> "totalPrice";
            case STATUS -> "status";
            case CREATED_AT -> "createdAt";
        };
    }

    static Specification<BookingEntity> textSearch(String q) {
        if (q == null || q.isBlank()) {
            return (root, query, cb) -> null;
        }
        String needle = q.trim().toLowerCase(Locale.ROOT);
        // The booking number: the guest is given the last characters of the id ("#1a2b3c4d"), the staff lists show the
        // first. The end is matched from four characters on, or a one-letter search would return a slice of everything.
        String number = SearchText.literal(needle.startsWith("#") ? needle.substring(1) : needle);
        String ending = number.length() >= 4 ? "%" + number : number;
        String contains = "%" + SearchText.literal(needle) + "%";
        return (root, query, cb) -> cb.or(
                SearchText.nameMatches(cb, root.get("guestName"), needle),
                cb.like(cb.lower(root.get("guestEmail")), contains, SearchText.ESCAPE),
                SearchText.phoneMatches(cb, root.get("guestPhone"), needle),
                cb.like(cb.lower(root.get("externalReference")), contains, SearchText.ESCAPE),
                cb.like(root.get("id"), number.isEmpty() ? needle : number + "%", SearchText.ESCAPE),
                cb.like(root.get("id"), ending.isEmpty() ? needle : ending, SearchText.ESCAPE));
    }
}
