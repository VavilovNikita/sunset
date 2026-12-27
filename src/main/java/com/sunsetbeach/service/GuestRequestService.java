package com.sunsetbeach.service;

import com.sunsetbeach.entity.GuestRequestEntity;
import com.sunsetbeach.error.ConflictException;
import com.sunsetbeach.model.BookingCreateInput;
import com.sunsetbeach.model.OrderItemInput;
import com.sunsetbeach.repository.GuestRequestRepository;
import com.sunsetbeach.mapper.TimestampFormat;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Keeps a guest's repeated request from being carried out twice (the {@code Idempotency-Key} header). A guest whose
 * connection drops after the request arrived presses the button again; without this the second press is a second
 * booking or a second dish.
 *
 * <p>The claim is written <b>inside the transaction that does the work</b>, so the two can't come apart: a refused
 * request rolls its claim back and may be sent again, and a claim that is there means the work is there.
 */
@Service
public class GuestRequestService {

    private final GuestRequestRepository repository;
    private final Clock clock;

    public GuestRequestService(GuestRequestRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** True when the work is to be done: the first request with this key, or one without a key. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean claim(String key, String fingerprint) {
        return key == null || repository.claim(key, fingerprint, TimestampFormat.nowUtc(clock)) == 1;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void madeBooking(String key, String bookingId) {
        if (key != null) {
            repository.setBooking(key, bookingId);
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void madeOrder(String key, String orderId) {
        if (key != null) {
            repository.setOrder(key, orderId);
        }
    }

    /** What an earlier request with this key made; empty when there was none. 409 when it was a different request. */
    @Transactional(readOnly = true)
    public Optional<GuestRequestEntity> earlier(String key, String fingerprint) {
        if (key == null) {
            return Optional.empty();
        }
        Optional<GuestRequestEntity> earlier = repository.findById(key);
        if (earlier.isPresent() && !earlier.get().getFingerprint().equals(fingerprint)) {
            throw new ConflictException("This request was already used for something else. Reload the page and try again.");
        }
        return earlier;
    }

    static String bookingFingerprint(BookingCreateInput input) {
        return hash("booking", input.getRoomId(), input.getGuestName(), input.getGuestEmail(), input.getGuestPhone(),
                input.getCheckIn(), input.getCheckOut(), input.getAdults(), input.getChildren());
    }

    /** {@code door} is which order path it came through, {@code target} the booking or the order it is for. */
    static String orderFingerprint(String door, String target, List<OrderItemInput> items) {
        Object[] parts = new Object[2 + items.size() * 3];
        parts[0] = door;
        parts[1] = target;
        int i = 2;
        for (OrderItemInput item : items) {
            parts[i++] = item.getMenuItemId();
            parts[i++] = item.getQuantity();
            parts[i++] = item.getNote();
        }
        return hash(parts);
    }

    // Each part with its length in front, so two different requests can't run together into the same text.
    private static String hash(Object... parts) {
        StringBuilder text = new StringBuilder();
        for (Object part : parts) {
            String value = String.valueOf(part);
            text.append(value.length()).append(':').append(value).append(';');
        }
        return GuestAccountService.sha256Hex(text.toString());
    }
}
